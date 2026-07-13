# Item Season Tag

## Summary and motivation

Wardrobe recommendations were surfacing winter clothes in the middle of summer:
"least worn" naturally floats items the user isn't wearing *because of the
weather*, not because they're neglected. This feature adds a **season tag** to
each garment — `winter`, `summer`, or `all` (year-round) — settable from the
item detail screen and visible as a badge on the wardrobe grid.

Scope note: this feature only adds the *data* and the *UI to set/see it*.
Filtering recommendations/statistics by season is deliberately left for a
follow-up.

## Schema/data model changes

`clothing_items` documents gain one optional field:

```
season: "winter" | "summer" | "all"
```

- **Before:** field absent.
- **After:** written by `/set-item-season`. Absent field is read as `"all"`
  everywhere (legacy items need no migration).

## Architecture and data flow

```
Item detail screen → SeasonSelector chips (All year / Summer / Winter)
  → viewModel.setSeason(season)            // optimistic update, revert on error
    → POST /set-item-season { "item_id": ..., "season": ... }
      → set_item_season_handler (main.py)
        → functions.item_detail.set_item_season(item_id, season)
            - validate season ∈ {winter, summer, all}
            - clothing_items/<id>.update({season})
```

Reads:
- `/get-item-images` now returns `season` (default `"all"`), which seeds the
  detail screen's selector.
- `/list-items` now returns `season` per entry; the wardrobe grid shows a
  snowflake/sun badge for explicitly tagged items (no badge for `"all"`).
- Returning to the wardrobe grid from another screen triggers a quiet re-sync
  (`onScreenEntered`) so a just-changed season badge shows immediately.

## New endpoint

`POST /set-item-season` (Cloud Function `set-item-season`, entry point
`set_item_season_handler`)

Request: `{ "item_id": "<id>", "season": "winter" | "summer" | "all" }`
Response: `{ "success": true, "item_id": "<id>", "season": "<season>" }`
(`400` on invalid/missing season, `404` if the item does not exist.)

## Files modified

### Backend
- `backend/functions/item_detail.py` — added `VALID_SEASONS` and
  `set_item_season(item_id, season)`; `get_item_images` now returns `season`.
- `backend/functions/list_items.py` — each entry now includes `season`.
- `backend/main.py` — added `set_item_season_handler` Cloud Function (CORS +
  API key, mirroring the other handlers).
- `scripts/deploy.sh` — registered `set-item-season` as function #10
  (entry point `set_item_season_handler`).

### Android
- `data/api/ApiConfig.kt` — added `SET_ITEM_SEASON_URL`.
- `data/model/Models.kt` — added `Season` enum (backend value + label,
  `fromBackend` defaulting to `ALL`), `SetItemSeasonRequest` /
  `SetItemSeasonResponse`; added `season` to `ItemListEntry` and
  `ItemImagesResponse`.
- `data/api/UniformDistApi.kt` — added `setItemSeason(...)`.
- `ui/screens/itemdetail/ItemDetailViewModel.kt` — added `season` /
  `isSavingSeason` state and `setSeason()` (optimistic, reverts on failure).
- `ui/screens/itemdetail/ItemDetailScreen.kt` — added `SeasonSelector`
  (three `FilterChip`s with sun/snowflake icons) between the stat cards and
  the photo list.
- `ui/screens/itemslist/ItemsListScreen.kt` — `ItemCell` shows a top-left
  season badge for winter/summer items; screen calls `onScreenEntered()` on
  (re)entry.
- `ui/screens/itemslist/ItemsListViewModel.kt` — added `onScreenEntered()`:
  quiet re-sync on every screen entry after the first (init already syncs),
  so season changes made in item detail appear on return.

## Key implementation details

- **`"all"` as the default, not `null`.** Backend reads use
  `data.get('season', 'all')` so legacy documents behave identically to
  explicitly year-round ones; the Android `Season.fromBackend(null)` also maps
  to `ALL`. No migration needed.
- **Validation server-side.** `set_item_season` rejects anything outside
  `winter/summer/all` with a 400, so arbitrary strings can't creep into the
  schema.
- **Optimistic UI with revert.** The detail screen flips the chip immediately;
  on API failure the ViewModel restores the previous season and surfaces the
  error.
- **Badge only when informative.** The grid shows no badge for `ALL` items —
  the tag is opt-in signal, not noise on every card.
- **Cache compatibility.** `ItemListEntry.season` is nullable with a default,
  so previously persisted `WardrobeStore` JSON (without the field) still
  deserializes.

## Deploy & verification (done 2026-07-13)

- **Deployed:** `bash scripts/deploy.sh set-item-season get-item-images
  list-items` — `set-item-season` is new; the other two were redeployed so
  their responses include `season`.
- **URL verified:** `gcloud functions describe set-item-season ...` →
  `https://set-item-season-u7f42vzzaq-uc.a.run.app`, which **matches**
  `ApiConfig.SET_ITEM_SEASON_URL` (predicted shared-suffix host was correct).
- **Endpoint smoke test (no real item modified):** POST without `X-API-Key` →
  401; POST with key + empty body → 400; `season: "spring"` → 400
  `Invalid season`; unknown `item_id` → 404 `Item not found`.
- **Read path verified:** live `/list-items` now returns `season: "all"` for
  legacy items.

## Known follow-ups (non-blocking)

- Use the season tag to filter recommendations/statistics (the original
  motivation) — intentionally out of scope here.
- Optionally let Gemini guess a season at item-creation time
  (`add_new_item` currently writes no `season`, so new items default to
  year-round).
- No unit tests, consistent with the backend's existing sparse coverage.

## Related commit hash(es)

- `13b112d` — Add winter/summer season tagging for wardrobe items
