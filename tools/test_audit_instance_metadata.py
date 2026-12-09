"""Deterministic schema tests only; fixtures are not seismic observations."""
import csv
import tempfile
import unittest
from pathlib import Path
from audit_instance_metadata import audit

class MetadataAuditTest(unittest.TestCase):
    def test_screening(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"metadata.csv"
            with path.open("w",newline="") as stream:
                writer=csv.writer(stream)
                writer.writerow(["trace_channel","trace_p_arrival_sample","trace_s_arrival_sample","source_id","station_code","station_network_code"])
                writer.writerows([["HN","100","200","e1","s1","n1"],["HN","100","200","e1","s2","n1"],["HH","100","200","e2","s1","n1"],["HN","nan","200","e3","s1","n1"],["HN","200","100","e4","s1","n1"],["HN","100","200","","s1","n1"]])
            result=audit(path)
            self.assertEqual(result["counts"]["total"],6)
            self.assertEqual(result["counts"]["eligible_metadata"],2)
            self.assertEqual(result["counts"]["not_HN"],1)
            self.assertEqual(result["counts"]["invalid_or_missing_picks"],2)
            self.assertEqual(result["counts"]["missing_identity"],1)
            self.assertEqual(result["distinct_eligible_events"],1)
            self.assertEqual(result["distinct_eligible_stations"],2)
            self.assertEqual(len(result["metadata_sha256"]),64)
    def test_missing_schema(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"metadata.csv"
            path.write_text("unknown\n1\n")
            with self.assertRaises(ValueError):
                audit(path)

if __name__=="__main__":
    unittest.main()
