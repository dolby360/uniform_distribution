# Removal of Outfit Matching, One Photo per New Item

## Summary and motivation

The app was built around a daily outfit photo: Gemini found the shirt and
pants, Vertex AI turned each into an embedding, and a similarity search picked
the closest known item. In practice, tapping today's clothes in the wardrobe
grid is faster than taking a photo and waiting. So the whole matching pipeline
is gone, and photos are only used to add new clothes: a photo of a shirt on the
Shirts tab, a photo of pants on the Pants tab.

## Schema/data model changes

| | Before | After |
|---|---|---|
| `clothing_items` | `embeddings` map (1408 floats per sample) | no longer written or read |
| `wear_logs` | `confidence_score`, `original_image_url` | no longer written |
| New item | created with one wear logged | created unworn (`wear_count: 0`) |

Old documents keep their old fields; nothing reads them. New items store a
`gs://` path in `image_urls`.

## Architecture and data flow

```
Wardrobe, Shirts tab ── "Add shirt" ─┐
Wardrobe, Pants tab  ── "Add pants" ─┴▶ Camera / gallery ─▶ Crop ─▶ Save
                                                                     │
     POST /add-new-item { item_type, image: base64 JPEG } ◀──────────┘
       → upload to cropped-items/ → create clothing_items doc
     back to the wardrobe, which refreshes

Tap an item ─▶ POST /confirm-match { item_id, item_type, worn_at? } ─▶ wear logged
```

| Endpoint | Change |
|---|---|
| `process-outfit`, `process-manual-crop` | removed |
| `add-new-item` | takes the photo itself; 512 MB / 30 s, needs `STORAGE_BUCKET` |
| `confirm-match` | only logs a wear; name kept so the URL stays the same |

## Files modified

### Backend
- Deleted: `embeddings/`, `gemini/`, `utils/`, `functions/process_outfit.py`,
  `functions/process_manual_crop.py`, and their tests and manual scripts.
- `main.py`, `functions/main.py` — two handlers removed, two simplified.
- `functions/add_new_item.py` — uploads the photo and creates the item.
- `functions/confirm_match.py`, `functions/item_detail.py`, `schemas/`,
  `scripts/merge_items.py` — embedding handling removed.
- `storage/storage_client.py` — `upload_original_photo` removed.
- `requirements.txt` — Gemini, Vertex AI and numpy dropped.
- `tests/test_add_and_log.py` — new.

### Android
- Deleted: `ui/screens/confirmation/`, `CameraViewModel`.
- `ui/screens/crop/` — `ManualCrop*` became `CropScreen` / `CropViewModel`
  (one garment, one step); `CropGeometry.kt` is new.
- `CameraScreen`, `Screen`, `NavGraph` — carry the item type.
- `ItemsListScreen` — the button follows the selected tab.
- `data/` — matching requests and models removed.

### Deploy
- `scripts/deploy.sh` — both functions removed, the rest renumbered 1-8;
  `GEMINI_API_KEY` and `GCP_REGION` no longer required.

## Key implementation details

- **Crop fix.** The old manual crop scaled by the whole view and ignored the
  empty bars around a fitted photo, so the saved area could be off.
  `toPixelCrop` maps through the photo's real on-screen rectangle.
- **Upload size.** The app shrinks the crop to 1600 px on its longest side.
- Terraform is unchanged: it never managed the functions, Vertex AI or Gemini.

## Rollout

The old app stops being able to add clothes once `add-new-item` is redeployed,
so do these close together:

1. `bash scripts/deploy.sh add-new-item confirm-match delete-item-image`
2. Install the new app (`make upload`).
3. Delete the old functions:
   - `gcloud functions delete process-outfit --gen2 --region=us-central1`
   - `gcloud functions delete process-manual-crop --gen2 --region=us-central1`
4. If nothing else in the project uses Vertex AI:
   `gcloud services disable aiplatform.googleapis.com`
5. Delete the Gemini API key in Google AI Studio and drop `GEMINI_API_KEY`
   from `backend/.env`.

## Related commit hash(es)

- `b9dc5fe` — Remove outfit matching; add new clothes one photo at a time
