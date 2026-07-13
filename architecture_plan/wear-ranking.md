# Wear Ranking ("What to Wear")

## Summary and motivation

The wardrobe grid was ordered by lifetime `wear_count`, which is descriptive
but bad advice: it happily suggests the shirt you wore two days ago, and a
brand-new item has to "catch up" against years of history before it stops
dominating the top of the list. This feature turns the `/list-items` order
into a real recommendation — **spread wear evenly so you're never seen in the
same clothes all the time**:

1. **Not two weeks in a row.** Anything worn in the last 7 days takes a flat
   cliff penalty and drops down the list.
2. **Only the last 6 weeks count.** All wears are still logged forever, but
   ranking ignores anything older than 42 days, so new items compete on equal
   footing immediately.
3. **Season first.** In-season items always rank above year-round ones;
   off-season items sink to the bottom (still visible — you can wear them,
   they're just not recommended). Delivers the follow-up called out in
   [item-season.md](item-season.md) and
   [current-season-detection.md](current-season-detection.md).

## Schema/data model changes

Nothing new is stored — the rank is computed on read. Two response changes to
`GET /list-items`:

- Each entry gains `recent_wears` (int): wears inside the 42-day window.
- The order of `shirts`/`pants` is now meaningful ("wear this next" first)
  and clients must render it as-is.

## Architecture and data flow

```
GET /list-items
  → load_recent_wears(db, now)                     [ONE wear_logs query, 42d]
      → counts:            item_id → wears in last 42 days
      → season_window_ids: item_ids worn in last 7 days
  → stream clothing_items (as before), each entry gains
      recent_wears = counts.get(item_id, 0)
  → infer_current_season(season_by_id, season_window_ids)
      (now a pure function — its private 7-day query was absorbed
       into load_recent_wears, so total Firestore reads went DOWN)
  → rank_items(entries, current_season) per type

Android: applyItems() renders response order verbatim
  (the old client-side re-sort by lifetime wear_count was removed)
```

## Ranking rules

Sort key per item: `(season_tier ↑, score ↓, days_since_worn ↓, id ↑)`.

| Tier | Condition (when a season is detected) |
|------|----------------------------------------|
| 0 | `item.season == current_season` (in-season) |
| 1 | `'all'` / untagged (year-round) |
| 2 | opposite season (bottom, never hidden) |

When `current_season` is `None` there's no signal to demote anything —
everything shares tier 0 and ordering is score-only.

```
score = -(RECENT_WEAR_WEIGHT × recent_wears)
        - (COOLDOWN_PENALTY if days_since_worn < COOLDOWN_DAYS else 0)

RANKING_WINDOW_DAYS = 42   RECENT_WEAR_WEIGHT = 10
COOLDOWN_DAYS       = 7    COOLDOWN_PENALTY   = 35
```

- The cliff equals 3.5 recent wears' worth — worn once yesterday (−45) ranks
  below worn four times but ten days ago (−40).
- **Tie-breaks:** longest-unworn first; never-worn items count as infinitely
  unworn, so they lead their tier (new items surface immediately). Final
  tie-break by item id keeps the grid stable across refreshes.
- **Boundaries:** the window query is inclusive (`worn_at >= now − 42d`);
  the cliff uses truncated day counts, so "worn 6d23h ago" is penalized and
  "worn 7d+ ago" is not.

## Files modified

### Backend
- `backend/functions/list_items.py` — ranking constants;
  `load_recent_wears()` (single 42-day query serving both ranking and season
  inference); `infer_current_season()` refactored pure (takes the worn-id set
  instead of querying); `season_tier()` / `rank_score()` / `rank_items()`;
  `list_items()` adds `recent_wears` per entry and replaces the old
  `by_recent` sort with the rank order.
- `backend/tests/test_ranking.py` — new; first pure unit-test file in the
  repo (no network/credentials). Covers the tier matrix, score formula and
  cliff boundary, tier-dominates-score, tie-breaks/determinism,
  `load_recent_wears` aggregation via a fake db stub, and
  `infer_current_season` regression.

### Android
- `data/model/Models.kt` — `ItemListEntry.recent_wears: Int = 0` (default so
  pre-feature cached JSON still deserializes).
- `ui/screens/itemslist/ItemsListViewModel.kt` — `applyItems()` no longer
  re-sorts by `wear_count`; backend order is rendered as-is.
- `data/model/ModelSerializationTest.kt` (test) — `recent_wears` parse +
  absent-field-defaults-to-zero cache back-compat.

No changes to `main.py` routing, Firestore schema, or indexes (the 42-day
query uses the same automatic single-field index as the old 7-day one).

## Key implementation details

- **One query serves two features.** `infer_current_season`'s private 7-day
  `wear_logs` query was replaced by tagging the 7-day subset while streaming
  the 42-day ranking window — net Firestore reads decreased despite the new
  feature. The query uses `.select(['item_id', 'worn_at'])` to skip payload
  fields.
- **The cliff reads `last_worn`, not the logs.** `last_worn` is
  monotonic-forward (`confirm_match.py` never regresses it on backdated
  wears), so `days_since_worn < 7` is exactly "worn within the last week" and
  backdated logs can't falsely trigger the penalty.
- **Ranking uses `wear_logs` counts, not `wear_count`.** The lifetime counter
  still exists and is displayed ("Worn N×"), but rank only sees the window —
  a backdated wear older than 42 days changes nothing, by design.
- **Client re-sort removed.** The Android app used to override backend order
  with `sortedBy { wear_count }`; that silent disagreement is gone, and the
  ranked order also lands in `WardrobeStore`, so next launch's instant cached
  render is already ranked.
- Score/tier are deliberately **not** exposed in the response — only
  `recent_wears` (a real fact, handy for `curl` debugging). Exposing the
  internals would invite clients to re-sort.

## Deploy & verification (done 2026-07-13)

- Backend: `python -m unittest tests.test_ranking` — 21 tests pass.
- Android: `gradlew :app:testDebugUnitTest` — serialization tests pass.
- **Deployed:** `bash scripts/deploy.sh list-items` (redeploy; same URL).
- **Verified live:** entries carry `recent_wears`; with `current_season:
  "summer"` detected, summer items lead, year-round follow, winter items sit
  at the bottom; items worn this week rank below rested/unworn peers.

## Known follow-ups (non-blocking)

- **Recency-weighted counts:** weight each wear by `1 − age/42` instead of
  flat counting, so a wear 40 days ago costs less than one 8 days ago.
- **Graduated cliff:** decay the penalty 35→0 across the 7 days to avoid the
  rank jump at day 7 (current hard edge is by explicit user preference).

## Related commit hash(es)

- `ffadcd8` — Rank wardrobe items as "what to wear next"
