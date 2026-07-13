# Delete Item

## Summary and motivation

Users need a way to remove a clothing item entirely from their wardrobe (e.g. an
item they no longer own, or a bad detection). The item detail screen already
supported deleting individual photos — and would delete the whole item only when
its *last* photo was removed — but there was no one-step "delete this item" action.

This feature adds a **long-press → confirm → delete** flow on the wardrobe grid
that removes an item along with all of its photos, embeddings, and wear history,
regardless of how many photos it has.

## Schema/data model changes

None. The Firestore schema is unchanged. Deletion removes:

- The `clothing_items/<item_id>` document
- Every blob referenced by its `image_urls` (or legacy singular `image_url`) in
  Cloud Storage
- All `wear_logs` documents where `item_id == <item_id>`

## Architecture and data flow

```
Long-press item cell (ItemsListScreen)
  → viewModel.requestDelete(item)            // sets pendingDeleteItem
  → confirm dialog (AlertDialog)
  → viewModel.confirmDelete()
      → OutfitRepository.deleteItem(itemId)
        → POST /delete-item { "item_id": ... }
          → delete_item_handler (main.py)
            → functions.item_detail.delete_item(item_id)
                - delete each Storage blob (best-effort)
                - delete all matching wear_logs
                - delete the item document
      → optimistically drop item from shirts/pants lists
      → sync() to reconcile with the backend
```

The optimistic removal makes the grid update instantly; the follow-up `sync()`
reconciles with the server and refreshes the on-disk wardrobe cache.

## New endpoint

`POST /delete-item` (Cloud Function `delete-item`, entry point
`delete_item_handler`)

Request: `{ "item_id": "<id>" }`
Response: `{ "success": true, "item_deleted": true, "item_id": "<id>" }`
(`404` if the item does not exist.)

Distinct from the existing `/delete-item-image`, which removes a single photo by
index and only cascades to a full delete on the last remaining photo.

## Files modified

### Backend
- `backend/functions/item_detail.py` — added `delete_item(item_id)`: deletes all
  images (best-effort per blob), all wear logs, and the item document.
- `backend/main.py` — added `delete_item_handler` Cloud Function (CORS + API key,
  mirroring the other handlers).
- `scripts/deploy.sh` — registered `delete-item` as function #9
  (entry point `delete_item_handler`).

### Android
- `data/api/ApiConfig.kt` — added `DELETE_ITEM_URL`.
- `data/model/Models.kt` — added `DeleteItemRequest` / `DeleteItemResponse`.
- `data/api/UniformDistApi.kt` — added `deleteItem(...)`.
- `data/repository/OutfitRepository.kt` — added `deleteItem(itemId)`.
- `ui/screens/itemslist/ItemsListViewModel.kt` — added `pendingDeleteItem` /
  `isDeleting` state and `requestDelete` / `cancelDelete` / `confirmDelete`.
- `ui/screens/itemslist/ItemsListScreen.kt` — `ItemCell` now uses
  `combinedClickable` (tap = mark worn, long-press = delete); added the
  confirmation `AlertDialog`.

## Key implementation details

- **Whole-item vs. per-image delete.** `delete_item` is independent of
  `delete_item_image`; it always tears down the entire item. Per-blob Storage
  deletes are wrapped in try/except so a missing blob can't block removing the
  rest of the item.
- **Optimistic UI.** `confirmDelete` filters the item out of the in-memory
  `shirts`/`pants` lists immediately, then calls `sync()` to reconcile and update
  the wardrobe cache.
- **Long-press gesture.** Switched the cell from `clickable` to
  `combinedClickable` (requires `@OptIn(ExperimentalFoundationApi::class)` on
  `ItemCell`). Tap still opens the mark-worn dialog; the info button still opens
  item detail.
- **Atomicity.** `delete_item` is not transactional, so it deletes the
  authoritative item document **first**, then its wear logs, then its blobs. A
  crash/timeout mid-teardown can therefore leave only *invisible* orphans
  (wear_logs keyed by a now-dead `item_id`, or storage blobs) — never a
  half-deleted item that still shows in the wardrobe.
- **Cache durability.** On a successful delete the ViewModel persists the
  trimmed lists to `WardrobeStore` immediately (not only via the follow-up
  `sync()`), so a failed background reconcile can't resurrect the deleted item
  from the disk cache on next launch.
- **Quiet reconcile.** The post-delete `sync()` is called with
  `surfaceErrors = false`; a transient refresh failure is reflected only by the
  `SyncIndicator`, not as an alarming error snackbar after "Item deleted".

## Deploy & verification (done 2026-06-29)

- **Deployed:** `bash scripts/deploy.sh delete-item` (Gen2, entry point
  `delete_item_handler`, us-central1).
- **URL verified:** `gcloud functions describe delete-item --region=us-central1
  --gen2 --format="value(serviceConfig.uri)"` →
  `https://delete-item-u7f42vzzaq-uc.a.run.app`, which **matches**
  `ApiConfig.DELETE_ITEM_URL` (the predicted shared-suffix host was correct; no
  app change needed). If a future redeploy in a migrated project returns a
  different host, update `ApiConfig.DELETE_ITEM_URL` to the `describe` output.
- **Endpoint smoke test (no real item deleted):** OPTIONS → 204; POST without
  `X-API-Key` → 401; POST with key + no `item_id` → 400; POST with key + unknown
  `item_id` → 404 `Item not found`.

## Known follow-ups (non-blocking)

- No unit test yet for `delete_item` (consistent with the backend's existing
  sparse coverage — `delete_item_image`/`get_item_images` are also untested).
- The sibling `delete_item_image` still deletes its blob/doc in the original
  order; the same delete-doc-first reordering could be applied there for
  consistency.

## Related commit hash(es)

- `1558338` — Add full item deletion via long-press on wardrobe grid
