import unittest
from datetime import datetime, timedelta, timezone

from functions.list_items import (
    COOLDOWN_DAYS,
    COOLDOWN_PENALTY,
    RANKING_WINDOW_DAYS,
    RECENT_WEAR_WEIGHT,
    SEASON_WINDOW_DAYS,
    infer_current_season,
    load_recent_wears,
    rank_items,
    rank_score,
    season_tier,
)


def entry(id, season='all', recent_wears=0, days_since_worn=None):
    """Minimal item entry with just the fields ranking reads."""
    return {
        'id': id,
        'season': season,
        'recent_wears': recent_wears,
        'days_since_worn': days_since_worn,
    }


class TestSeasonTier(unittest.TestCase):

    def test_no_current_season_collapses_to_one_tier(self):
        for item_season in ('winter', 'summer', 'all', None):
            self.assertEqual(season_tier(item_season, None), 0)

    def test_matching_season_is_top_tier(self):
        self.assertEqual(season_tier('winter', 'winter'), 0)
        self.assertEqual(season_tier('summer', 'summer'), 0)

    def test_year_round_is_middle_tier(self):
        for current in ('winter', 'summer'):
            self.assertEqual(season_tier('all', current), 1)
            self.assertEqual(season_tier(None, current), 1)

    def test_off_season_is_bottom_tier(self):
        self.assertEqual(season_tier('summer', 'winter'), 2)
        self.assertEqual(season_tier('winter', 'summer'), 2)


class TestRankScore(unittest.TestCase):

    def test_unworn_item_scores_zero(self):
        self.assertEqual(rank_score(0, None), 0)

    def test_each_recent_wear_costs_weight(self):
        self.assertEqual(rank_score(3, 30), -3 * RECENT_WEAR_WEIGHT)

    def test_cooldown_cliff_applies_within_window(self):
        self.assertEqual(rank_score(1, 0), -RECENT_WEAR_WEIGHT - COOLDOWN_PENALTY)
        self.assertEqual(
            rank_score(1, COOLDOWN_DAYS - 1),
            -RECENT_WEAR_WEIGHT - COOLDOWN_PENALTY,
        )

    def test_no_cliff_at_exactly_cooldown_days(self):
        self.assertEqual(rank_score(1, COOLDOWN_DAYS), -RECENT_WEAR_WEIGHT)

    def test_never_worn_is_never_penalized(self):
        self.assertEqual(rank_score(0, None), 0)


class TestRankItems(unittest.TestCase):

    def test_never_worn_leads_its_tier(self):
        items = [
            entry('worn', recent_wears=1, days_since_worn=20),
            entry('new'),
        ]
        self.assertEqual([i['id'] for i in rank_items(items, None)], ['new', 'worn'])

    def test_cliff_outweighs_moderate_wear_count(self):
        # Worn once yesterday (score -45) ranks below worn 4x but 10 days ago
        # (score -40): the cliff is what enforces "not two weeks in a row".
        items = [
            entry('yesterday', recent_wears=1, days_since_worn=1),
            entry('busy_but_rested', recent_wears=4, days_since_worn=10),
        ]
        self.assertEqual(
            [i['id'] for i in rank_items(items, None)],
            ['busy_but_rested', 'yesterday'],
        )

    def test_season_tier_dominates_score(self):
        items = [
            entry('new_off_season', season='summer'),
            entry('heavy_in_season', season='winter', recent_wears=5,
                  days_since_worn=1),
            entry('year_round', season='all', recent_wears=0,
                  days_since_worn=30),
        ]
        self.assertEqual(
            [i['id'] for i in rank_items(items, 'winter')],
            ['heavy_in_season', 'year_round', 'new_off_season'],
        )

    def test_equal_scores_break_by_longest_unworn(self):
        items = [
            entry('recent', recent_wears=1, days_since_worn=10),
            entry('older', recent_wears=1, days_since_worn=40),
        ]
        self.assertEqual([i['id'] for i in rank_items(items, None)],
                         ['older', 'recent'])

    def test_fully_equal_items_order_by_id(self):
        items = [entry('b'), entry('a')]
        self.assertEqual([i['id'] for i in rank_items(items, None)], ['a', 'b'])
        # Same result regardless of input order.
        self.assertEqual([i['id'] for i in rank_items(items[::-1], None)],
                         ['a', 'b'])


class FakeLog:
    def __init__(self, item_id, worn_at):
        self._data = {'item_id': item_id, 'worn_at': worn_at}

    def to_dict(self):
        return self._data


class FakeDb:
    """Stub matching db.collection('wear_logs').where(...).select(...).stream()."""

    def __init__(self, logs):
        self.logs = logs
        self.where_args = None

    def collection(self, name):
        assert name == 'wear_logs'
        return self

    def where(self, field, op, value):
        self.where_args = (field, op, value)
        return self

    def select(self, fields):
        return self

    def stream(self):
        # Apply the >= filter like Firestore would.
        _, _, cutoff = self.where_args
        return iter(log for log in self.logs
                    if log.to_dict()['worn_at'] >= cutoff)


class TestLoadRecentWears(unittest.TestCase):

    def setUp(self):
        self.now = datetime(2026, 7, 13, 12, 0, tzinfo=timezone.utc)

    def days_ago(self, days):
        return self.now - timedelta(days=days)

    def test_counts_aggregate_per_item_within_window(self):
        db = FakeDb([
            FakeLog('shirt1', self.days_ago(1)),
            FakeLog('shirt1', self.days_ago(20)),
            FakeLog('pants1', self.days_ago(41)),
            FakeLog('shirt1', self.days_ago(RANKING_WINDOW_DAYS + 5)),  # outside
        ])
        counts, _ = load_recent_wears(db, self.now)
        self.assertEqual(counts, {'shirt1': 2, 'pants1': 1})

    def test_season_window_excludes_older_wears(self):
        db = FakeDb([
            FakeLog('recent', self.days_ago(SEASON_WINDOW_DAYS - 1)),
            FakeLog('older', self.days_ago(SEASON_WINDOW_DAYS + 1)),
        ])
        counts, season_ids = load_recent_wears(db, self.now)
        self.assertEqual(season_ids, {'recent'})
        self.assertEqual(counts, {'recent': 1, 'older': 1})

    def test_queries_ranking_window(self):
        db = FakeDb([])
        load_recent_wears(db, self.now)
        field, op, cutoff = db.where_args
        self.assertEqual((field, op), ('worn_at', '>='))
        self.assertEqual(cutoff, self.now - timedelta(days=RANKING_WINDOW_DAYS))


class TestInferCurrentSeason(unittest.TestCase):

    def test_unanimous_season_wins(self):
        seasons = {'a': 'winter', 'b': 'winter', 'c': 'all'}
        self.assertEqual(infer_current_season(seasons, {'a', 'b', 'c'}), 'winter')

    def test_mixed_seasons_are_inconclusive(self):
        seasons = {'a': 'winter', 'b': 'summer'}
        self.assertIsNone(infer_current_season(seasons, {'a', 'b'}))

    def test_only_year_round_wears_are_inconclusive(self):
        self.assertIsNone(infer_current_season({'a': 'all'}, {'a'}))
        self.assertIsNone(infer_current_season({}, set()))

    def test_deleted_items_are_skipped(self):
        seasons = {'a': 'summer'}
        self.assertEqual(infer_current_season(seasons, {'a', 'deleted-id'}),
                         'summer')


if __name__ == '__main__':
    unittest.main()
