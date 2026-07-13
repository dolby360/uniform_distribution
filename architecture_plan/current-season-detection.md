# Current Season Detection

## Summary and motivation

Builds on [item-season.md](item-season.md). Now that garments carry a
winter/summer/all tag, the app can infer *which season it currently is* from
actual behavior: **look one week back — if every season-tagged item worn in
that window carries the same tag, that tag is the current season.** E.g. if
everything worn last week was tagged summer, it's summer.

The detected season is surfaced as a small sun/snowflake pill next to the
"My Wardrobe" title. Using it to filter recommendations/statistics remains a
follow-up (same deliberate scoping as the tag feature itself).

## Schema/data model changes

None. This is a derived, computed-on-read value — nothing new is stored.

## Architecture and data flow

```
GET /list-items
  → list_items()  (streams clothing_items as before)
      - builds season_by_id: item_id → season while streaming
      - infer_current_season(db, season_by_id, now):
          wear_logs where worn_at >= now - 7 days
            → distinct item_ids worn in the window
            → their season tags, skipping 'all' and deleted items
            → exactly one distinct tag? that's the season : None
  → response gains top-level current_season: "winter" | "summer" | null

Android: ListItemsResponse.current_season
  → ItemsListUiState.currentSeason (Season?, null = undetermined)
  → CurrentSeasonBadge pill in the wardrobe TopAppBar
```

## Inference rules

- **Window:** last 7 days of `wear_logs` (`SEASON_WINDOW_DAYS`), by `worn_at`.
- **Year-round items neither vote nor veto.** An 'all'-tagged shirt worn
  alongside winter pants doesn't block detecting winter.
- **Unanimity required.** Mixed winter+summer wears in the window → `null`.
- **No signal → no answer.** No wears, or only untagged/'all' items worn →
  `null` (badge hidden). Detection quality therefore improves as more items
  get tagged.
- **Deleted items** appearing in old wear logs are skipped (their id has no
  entry in `season_by_id`).

## Files modified

### Backend
- `backend/functions/list_items.py` — added `SEASON_WINDOW_DAYS` and
  `infer_current_season(db, season_by_id, now)`; `list_items()` collects
  `season_by_id` during its existing item stream and returns
  `current_season`.

### Android
- `data/model/Models.kt` — `ListItemsResponse` gains `current_season`
  (nullable, so cached wardrobe JSON without it still deserializes).
- `ui/screens/itemslist/ItemsListViewModel.kt` — `ItemsListUiState.currentSeason`
  (`Season?`); `applyItems` maps the backend value, treating `"all"`/null as
  undetermined.
- `ui/screens/itemslist/ItemsListScreen.kt` — `CurrentSeasonBadge` pill
  rendered next to the "My Wardrobe" title when a season is detected.

## Key implementation details

- **Computed inside `/list-items`, not a new endpoint.** The item stream
  already yields every item's season, so inference costs one extra Firestore
  query (last week's wear logs — a small, naturally bounded set). No new
  Cloud Function, deploy target, or app URL.
- **`worn_at >= cutoff` range query** uses Firestore's automatic single-field
  index; no composite index needed.
- **Set semantics.** Wears are deduplicated to distinct items, so wearing one
  winter coat five times counts once — the rule is "everything I wore was
  X-season", not a weighted vote.

## Deploy & verification (done 2026-07-13)

- **Deployed:** `bash scripts/deploy.sh list-items` (redeploy; same URL).
- **Verified live:** `/list-items` returns the new top-level
  `current_season` key — and immediately detected `"summer"` from real data
  (all season-tagged items worn in the past week were tagged summer).
- App rebuilt and installed on device.

## Known follow-ups (non-blocking)

- Use `current_season` to filter "least worn" recommendations (the original
  motivation for season tags).
- Consider a majority-vote or ratio threshold instead of strict unanimity if
  unanimity proves too brittle once many items are tagged.

## Related commit hash(es)

- `18eafae` — Show current season inferred from recent wear history
