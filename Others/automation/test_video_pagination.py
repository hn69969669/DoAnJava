"""Offline M4 verifier tests. All navigation is served by in-memory HTML fixtures."""
from pathlib import Path
import sys
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "Others" / "cong-cu"))
from kiem_tra_youtube import check_repeat, read_cards


def card(item, video=None):
    link = f'<a href="https://www.youtube.com/watch?v={video}">YouTube</a>' if video else ''
    return f'<article data-video-id="{item}">{link}</article>'


def next_link(target):
    return f'<a rel="next" href="{target}">Sau</a>'


class VideoPaginationTest(unittest.TestCase):
    def test_single_page_old_jar_and_unlinked_demo(self):
        get = Mock()
        self.assertEqual(read_cards(get, card(1) + card(2), 2), {1: None, 2: None})
        old = ''.join(card(n, f'vid{n:08}') for n in range(50))
        self.assertEqual(len(read_cards(get, old, 50)), 50)
        get.assert_not_called()

    def test_six_pages_keep_every_id_in_order(self):
        items = {n: f'vid{n:08}' for n in range(121, 0, -1)}
        pages = {}
        for i in range(6):
            batch = list(items.items())[24 * i:24 * (i + 1)]
            pages[f'/videos?page={i}'] = ''.join(card(*pair) for pair in batch)
            if i < 5:
                pages[f'/videos?page={i}'] += next_link(f'/videos?page={i+1}')
        result = read_cards(pages.__getitem__, pages['/videos?page=0'], len(items))
        self.assertEqual(list(result.items()), list(items.items()))

    def test_invalid_navigation_is_rejected_before_get(self):
        first = next_link('/videos?page=1')
        for page in (first, card(1), card(1) + first + first, card(1) + '<a rel="next">',
                     *(card(1) + next_link(path) for path in (
                         'https://example.test/videos?page=1', '//example.test/videos?page=1',
                         '/videos?page=0', '/videos?page=2', '/videos?page=1&x=1', '/sources'))):
            with self.subTest(page=page):
                get = Mock()
                with self.assertRaises(RuntimeError):
                    read_cards(get, page, 2)
                get.assert_not_called()

    def test_duplicate_item_link_or_cycle_invalidates_evidence(self):
        first = card(1, 'demoVideo01')
        more = next_link('/videos?page=1')
        for page, second, count in ((first + first, '', 2), (first + more, first, 2),
                                    (first + more, card(2, 'demoVideo01'), 2),
                                    (first + more, card(2) + more, 3),
                                    (first + more, card(2), 1)):
            with self.subTest(page=page, second=second, count=count):
                with self.assertRaises(RuntimeError):
                    read_cards(lambda _: second, page, count)

    def test_fixture_repeat_exact_but_real_playlist_can_change(self):
        old = {'a': {'item_id': 1, 'verified_at': '2026-12-16T12:00:00+07:00'}}
        fresh = {'a': {'item_id': 1, 'verified_at': '2026-12-16T12:05:00+07:00'}}
        expanded = {**fresh, 'b': {'item_id': 2, 'verified_at': '2026-12-16T12:05:00+07:00'}}
        self.assertEqual(check_repeat(old, fresh, True), 1)
        self.assertEqual(check_repeat(old, expanded, False), 1)
        with self.assertRaises(RuntimeError):
            check_repeat(old, expanded, True)
        for second in (old, {'b': expanded['b']}, {'a': expanded['b']}):
            with self.subTest(second=second):
                with self.assertRaises(RuntimeError):
                    check_repeat(old, second, False)


if __name__ == '__main__':
    unittest.main()
