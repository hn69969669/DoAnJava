import unittest
from run import choose, load_cards


class QueueTest(unittest.TestCase):
    def setUp(self):
        self.cards = load_cards()

    def test_verify_first_then_manual_stays_off(self):
        self.assertEqual(choose(self.cards, {})["id"], "QA-01")
        self.assertIsNone(choose(self.cards, {"QA-01": {}}))

    def test_agent_opt_in_obeys_dependencies(self):
        self.assertEqual(choose(self.cards, {"QA-01": {}}, True)["id"], "QA-02")
        self.assertEqual(choose(self.cards, {"QA-01": {}, "QA-02": {}}, True)["id"], "QA-03")

    def test_manual_never_selected_by_runner(self):
        done = {name: {} for name in ("QA-01", "QA-02", "QA-03")}
        self.assertIsNone(choose(self.cards, done, True))


if __name__ == "__main__":
    unittest.main()
