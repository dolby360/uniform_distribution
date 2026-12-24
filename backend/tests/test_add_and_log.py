import base64
import os
import unittest
from unittest.mock import MagicMock, patch

os.environ['API_KEY'] = 'test-key'

from flask import Flask, request

import main
from functions.add_new_item import add_new_item
from functions.confirm_match import confirm_match
from functions.item_detail import delete_item_image


class TestAddNewItem(unittest.TestCase):

    def setUp(self):
        db_patch = patch('functions.add_new_item.firestore.Client')
        storage_patch = patch('functions.add_new_item.StorageClient')
        self.db = db_patch.start().return_value
        self.storage = storage_patch.start().return_value
        self.addCleanup(patch.stopall)
        self.storage.upload_cropped_item.return_value = 'gs://bucket/x.jpg'
        self.db.collection.return_value.add.return_value = (None, MagicMock(id='new1'))

    def test_uploads_photo_and_creates_unworn_item(self):
        for item_type in ('shirt', 'pants'):
            with self.subTest(item_type):
                self.assertEqual(add_new_item(item_type, b'jpeg'),
                                 {'success': True, 'item_id': 'new1'})
                self.assertEqual(self.storage.upload_cropped_item.call_args.args[:2],
                                 (b'jpeg', item_type))
                self.db.collection.assert_called_with('clothing_items')
                doc = self.db.collection.return_value.add.call_args.args[0]
                self.assertEqual(doc['type'], item_type)
                self.assertEqual(doc['image_urls'], ['gs://bucket/x.jpg'])
                self.assertEqual(doc['wear_count'], 0)
                self.assertIsNone(doc['last_worn'])
                self.assertNotIn('embeddings', doc)

    def test_rejects_unknown_type_without_writing(self):
        self.assertFalse(add_new_item('hat', b'jpeg')['success'])
        self.storage.upload_cropped_item.assert_not_called()
        self.db.collection.assert_not_called()


class TestHandlers(unittest.TestCase):

    def call(self, handler, body):
        with patch('auth.API_KEY', 'test-key'), Flask(__name__).test_request_context(
                method='POST', json=body, headers={'X-API-Key': 'test-key'}):
            response, status, _ = handler(request)
            return response.get_json(), status

    def test_add_new_item_decodes_image(self):
        with patch('functions.add_new_item.add_new_item',
                   return_value={'success': True, 'item_id': 'new1'}) as add:
            body, status = self.call(main.add_new_item_handler, {
                'item_type': 'pants', 'image': base64.b64encode(b'jpeg').decode()})
        self.assertEqual((status, body['item_id']), (200, 'new1'))
        add.assert_called_once_with('pants', b'jpeg')

    def test_add_new_item_requires_type_and_image(self):
        for body in ({}, {'item_type': 'shirt'}, {'image': 'eA=='},
                     {'item_type': 'shirt', 'image': ''}):
            with self.subTest(body):
                self.assertEqual(self.call(main.add_new_item_handler, body)[1], 400)

    def test_confirm_match_needs_only_the_item(self):
        with patch('functions.confirm_match.confirm_match',
                   return_value={'success': True}) as confirm:
            _, status = self.call(main.confirm_match_handler,
                                  {'item_id': 'a', 'item_type': 'shirt'})
        self.assertEqual(status, 200)
        confirm.assert_called_once_with('a', 'shirt', worn_at=None)

    def test_matching_endpoints_are_gone(self):
        self.assertFalse(hasattr(main, 'process_outfit'))
        self.assertFalse(hasattr(main, 'process_manual_crop_handler'))


class TestItemsWithoutEmbeddings(unittest.TestCase):
    """New items have no embeddings; old ones may still carry them."""

    def test_confirm_match_logs_wear(self):
        with patch('functions.confirm_match.firestore.Client') as client:
            db = client.return_value
            ref = db.collection.return_value.document.return_value
            ref.get.return_value.to_dict.return_value = {'wear_count': 1, 'last_worn': None}
            result = confirm_match('a', 'shirt')
        self.assertTrue(result['success'])
        self.assertEqual(set(ref.update.call_args.args[0]), {'wear_count', 'last_worn'})
        log = db.collection.return_value.add.call_args.args[0]
        self.assertEqual(set(log), {'item_id', 'item_type', 'worn_at'})

    def test_delete_one_of_several_images(self):
        with patch('functions.item_detail.firestore.Client') as client, \
                patch('functions.item_detail.StorageClient') as storage:
            ref = client.return_value.collection.return_value.document.return_value
            ref.get.return_value.to_dict.return_value = {'image_urls': ['u0', 'u1', 'u2']}
            result = delete_item_image('a', 1)
        self.assertEqual(result['remaining_images'], 2)
        storage.return_value.delete_image.assert_called_once_with('u1')
        ref.update.assert_called_once_with({'image_urls': ['u0', 'u2']})


if __name__ == '__main__':
    unittest.main()
