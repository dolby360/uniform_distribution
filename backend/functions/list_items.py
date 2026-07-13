import sys
import os
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..')))

from datetime import datetime, timedelta, timezone
from google.cloud import firestore
from storage.storage_client import StorageClient

# How far back to look when inferring the current season from wear history.
SEASON_WINDOW_DAYS = 7

# Ranking: only wears inside this window count toward an item's rank, so a
# new item competes on recent behaviour instead of chasing lifetime wear_count.
RANKING_WINDOW_DAYS = 42
# Worn within this window -> flat cliff penalty ("not two weeks in a row").
COOLDOWN_DAYS = 7
# Score cost per wear inside the ranking window.
RECENT_WEAR_WEIGHT = 10
# Flat cost of the cooldown cliff (= 3.5 recent wears' worth).
COOLDOWN_PENALTY = 35


def load_recent_wears(db, now: datetime) -> tuple[dict, set]:
    """
    Aggregate the last RANKING_WINDOW_DAYS of wear logs in one query.

    Returns:
        (counts, season_window_ids):
        counts: item_id -> number of wears in the ranking window
        season_window_ids: item_ids worn within SEASON_WINDOW_DAYS, the
            input infer_current_season needs
    """
    cutoff = now - timedelta(days=RANKING_WINDOW_DAYS)
    season_cutoff = now - timedelta(days=SEASON_WINDOW_DAYS)
    counts: dict = {}
    season_window_ids: set = set()
    query = (
        db.collection('wear_logs')
        .where('worn_at', '>=', cutoff)
        .select(['item_id', 'worn_at'])
    )
    for log in query.stream():
        data = log.to_dict()
        item_id = data['item_id']
        counts[item_id] = counts.get(item_id, 0) + 1
        if data['worn_at'] >= season_cutoff:
            season_window_ids.add(item_id)
    return counts, season_window_ids


def infer_current_season(season_by_id: dict, worn_item_ids: set) -> str | None:
    """
    Infer the current season from the items worn recently.

    If every season-tagged item worn in the window carries the *same* tag,
    that tag is the current season. Year-round items ('all') are compatible
    with any season, so they neither vote nor veto. Mixed tags, or no tagged
    wears at all, mean we can't tell — return None.

    Args:
        season_by_id: item_id -> season for every existing clothing item
        worn_item_ids: ids of items worn within SEASON_WINDOW_DAYS
            (see load_recent_wears)

    Returns:
        'winter' | 'summer' | None
    """
    # Seasons of the worn items, skipping deleted items and year-round tags.
    seasons = {
        season_by_id[item_id]
        for item_id in worn_item_ids
        if season_by_id.get(item_id) not in (None, 'all')
    }

    return seasons.pop() if len(seasons) == 1 else None


def season_tier(item_season: str | None, current_season: str | None) -> int:
    """
    Season grouping for the ranked list. In-season items always outrank
    year-round ones, and off-season items sink to the bottom but stay
    visible (the user may still wear them). With no detected season there
    is no signal to demote anything, so everything shares one tier.
    """
    if current_season is None:
        return 0
    if item_season == current_season:
        return 0
    if item_season in (None, 'all'):
        return 1
    return 2


def rank_score(recent_wears: int, days_since_worn: int | None) -> int:
    """
    Higher = better candidate to wear next. Each wear in the ranking window
    costs RECENT_WEAR_WEIGHT points; anything worn within COOLDOWN_DAYS takes
    the flat COOLDOWN_PENALTY on top so it can't resurface a week later.
    """
    score = -RECENT_WEAR_WEIGHT * recent_wears
    if days_since_worn is not None and days_since_worn < COOLDOWN_DAYS:
        score -= COOLDOWN_PENALTY
    return score


def rank_items(items: list, current_season: str | None) -> list:
    """
    Order entries as "what to wear next": season tier, then score, then
    longest-unworn (never-worn leads its tier), then id so the order is
    stable across refreshes.
    """
    def key(item):
        days = item['days_since_worn']
        effective_days = float('inf') if days is None else days
        return (
            season_tier(item['season'], current_season),
            -rank_score(item['recent_wears'], days),
            -effective_days,
            item['id'],
        )
    return sorted(items, key=key)


def list_items() -> dict:
    """
    Return every clothing item, grouped by type, with signed thumbnail URLs.

    Used by the manual-wear-logging UI: the user needs to browse all items,
    not just the top-N from /statistics.

    Returns:
        {
          "shirts": [{ id, image_url, wear_count, last_worn, days_since_worn,
                       season, recent_wears }, ...],
          "pants":  [...],
          "current_season": "winter" | "summer" | null
        }
        Each list is ranked "what to wear next": in-season items first, then
        year-round, then off-season; within a tier, fewest wears in the last
        RANKING_WINDOW_DAYS first, with a flat penalty for anything worn in
        the last COOLDOWN_DAYS. Never-worn items lead their tier. Clients
        should render this order as-is.
        current_season is inferred from the last week's wear logs (see
        infer_current_season).
    """
    db = firestore.Client(project=os.getenv('GCP_PROJECT_ID'))
    storage = StorageClient()

    # Content hashes for all cropped items in one listing (cheap), so clients
    # can cache images by hash. Stored image_urls may be gs:// paths or https
    # signed URLs, so look up by normalized blob path. Signed URLs are still
    # generated per item (local crypto) and cached so duplicates sign once.
    hash_by_path = storage.get_hashes_by_path("cropped-items/")
    seen_urls: dict = {}
    def sign_url(url: str) -> str:
        if url not in seen_urls:
            seen_urls[url] = storage.get_signed_url(url)
        return seen_urls[url]

    now = datetime.now(timezone.utc)
    recent_counts, season_window_ids = load_recent_wears(db, now)

    shirts = []
    pants = []
    season_by_id = {}

    for doc in db.collection('clothing_items').stream():
        data = doc.to_dict()
        season_by_id[doc.id] = data.get('season', 'all')
        last_worn = data.get('last_worn')
        stored_url = data['image_urls'][0]
        entry = {
            'id': doc.id,
            'image_url': sign_url(stored_url),
            'image_hash': hash_by_path.get(storage._blob_path(stored_url)),
            'wear_count': data.get('wear_count', 0),
            'last_worn': last_worn.isoformat() if last_worn else None,
            'days_since_worn': (now - last_worn).days if last_worn else None,
            'season': data.get('season', 'all'),
            'recent_wears': recent_counts.get(doc.id, 0),
        }
        if data['type'] == 'shirt':
            shirts.append(entry)
        elif data['type'] == 'pants':
            pants.append(entry)

    current_season = infer_current_season(season_by_id, season_window_ids)

    return {
        'shirts': rank_items(shirts, current_season),
        'pants': rank_items(pants, current_season),
        'current_season': current_season,
    }
