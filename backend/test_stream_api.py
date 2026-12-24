"""Offline regression tests for the stream extraction/API helpers."""
import unittest
from unittest import mock

import main


FAKE_INFO = {
    'title': 'Test Song',
    'duration': 200,
    'formats': [
        {'ext': 'webm', 'acodec': 'opus', 'vcodec': 'none', 'abr': 141.5,
         'url': 'https://example.invalid/high.webm'},
        {'ext': 'webm', 'acodec': 'opus', 'vcodec': 'none', 'abr': 65.0,
         'url': 'https://example.invalid/low.webm'},
        {'ext': 'mp4', 'acodec': 'none', 'vcodec': 'avc1', 'tbr': 900,
         'url': 'https://example.invalid/video.mp4'},
    ],
}


class StreamApiTests(unittest.TestCase):
    def setUp(self):
        main.STREAM_CACHE.clear()

    def test_version_tuple(self):
        self.assertEqual(main._version_tuple('2026.8.19'), main.MIN_YTDLP_VERSION)
        self.assertGreater(main._version_tuple('2026.12.12'), main.MIN_YTDLP_VERSION)
        self.assertLess(main._version_tuple('2025.12.9'), main.MIN_YTDLP_VERSION)
        self.assertEqual(main._version_tuple('2026.8'), (2026, 8, 0))

    def test_audio_stream_variants(self):
        best, low = main._audio_stream_variants(FAKE_INFO['formats'])
        self.assertEqual(best['url'], 'https://example.invalid/high.webm')
        self.assertEqual(low['url'], 'https://example.invalid/low.webm')

    def test_get_stream_returns_both_variants_and_uses_cache(self):
        with mock.patch.object(main, '_in_process_extract', return_value=FAKE_INFO) as extract:
            client = main.app.test_client()
            first = client.get('/get-stream?id=ZZ2_NH52mVs')
            second = client.get('/get-stream?id=ZZ2_NH52mVs')
        self.assertEqual(first.status_code, 200)
        self.assertEqual(first.get_json()['streamUrl'], 'https://example.invalid/high.webm')
        self.assertEqual(first.get_json()['streamUrlLQ'], 'https://example.invalid/low.webm')
        self.assertEqual(second.status_code, 200)
        self.assertEqual(extract.call_count, 1)

    def test_invalid_video_id(self):
        client = main.app.test_client()
        response = client.get('/get-stream?id=bad_id_xyz')
        self.assertEqual(response.status_code, 400)

    def test_extraction_error_is_reported(self):
        with mock.patch.object(main, '_extract_stream_info',
                               side_effect=RuntimeError('Sign in to confirm you are not a bot')):
            response = main.app.test_client().get('/get-stream?id=ZZ2_NH52mVs')
        self.assertEqual(response.status_code, 502)
        self.assertIn('Sign in to confirm', response.get_json()['error'])


if __name__ == '__main__':
    unittest.main()
