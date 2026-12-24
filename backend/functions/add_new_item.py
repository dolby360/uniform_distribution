import sys
import os
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..')))

import uuid
from google.cloud import firestore
from storage.storage_client import StorageClient

VALID_ITEM_TYPES = ('shirt', 'pants')


def add_new_item(item_type: str, image_bytes: bytes) -> dict:
    """
    Add a new clothing item from a photo of that single garment.

    The item starts unworn; wears are logged from the wardrobe list.

    Args:
        item_type: 'shirt' or 'pants'
        image_bytes: JPEG photo of the garment

    Returns:
        Dict with new item ID
    """
    if item_type not in VALID_ITEM_TYPES:
        return {
            'success': False,
            'error': f"Invalid item_type '{item_type}' (valid: {', '.join(VALID_ITEM_TYPES)})"
        }

    db = firestore.Client(project=os.getenv('GCP_PROJECT_ID'))
    image_url = StorageClient().upload_cropped_item(
        image_bytes, item_type, str(uuid.uuid4())
    )

    _, doc_ref = db.collection('clothing_items').add({
        'type': item_type,
        'image_urls': [image_url],
        'created_at': firestore.SERVER_TIMESTAMP,
        'last_worn': None,
        'wear_count': 0
    })

    return {
        'success': True,
        'item_id': doc_ref.id
    }
