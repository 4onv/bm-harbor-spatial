import json
import unittest
from datetime import date
from pathlib import Path

from source_register import DEFAULT, age_in_days, csv_report, html_report, register, source_info


class SourceRegisterTests(unittest.TestCase):
    def setUp(self):
        self.bundle = json.loads(DEFAULT.read_text(encoding="utf-8"))

    def test_shipped_bundle_distinguishes_shared_citations(self):
        rows = register(self.bundle)
        ajaccio = [row for row in rows if row["port"] == "ajaccio"]
        self.assertEqual({r["role"] for r in ajaccio}, {"primary", "hidden"})
        self.assertEqual(len({r["record_id"] for r in ajaccio}), 2)
        self.assertEqual(len({r["domain"] for r in ajaccio}), 1)
        self.assertEqual(ajaccio[0]["age_days"], 102)

    def test_missing_record_is_visible(self):
        self.bundle["escales"][0]["primary_record"] = None
        self.assertIn("Missing primary record", [r["issue"] for r in register(self.bundle)])

    def test_age_uses_utc_and_rejects_naive_timestamps(self):
        day = date(2026, 12, 6)
        self.assertEqual(age_in_days("2026-12-06T01:00:00+02:00", day), 1)
        self.assertIsNone(age_in_days("2026-12-06", day))

    def test_inert_urls_and_literal_csv_text(self):
        self.assertTrue(source_info("javascript:confirm(1)")[1])
        self.assertTrue(source_info("https://[")[1])
        rows = register(self.bundle)
        rows[0]["record"] = "=2+3</script>"
        self.assertIn("'=2+3", csv_report(rows))
        self.assertNotIn("=2+3</script>", html_report(rows, self.bundle))

    def test_empty_export_keeps_fields(self):
        self.assertIn("source_url", csv_report([]))
        self.assertIn('"rows": []', html_report([], self.bundle))


if __name__ == "__main__":
    unittest.main()
