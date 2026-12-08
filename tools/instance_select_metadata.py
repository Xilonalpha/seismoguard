"""Stream official INSTANCE metadata CSV or CSV.bz2; output eligible reference rows.
See https://essd.copernicus.org/articles/13/5509/2021/ Table 2.
Selection does not certify channel units or download waveforms.
"""
import argparse
import bz2
import csv
import json
from decimal import Decimal, InvalidOperation

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("metadata")
    p.add_argument("--limit", type=int, default=100)
    a = p.parse_args()
    if not 1 <= a.limit <= 10000:
        p.error("limit must be 1..10000")
    opener = bz2.open if a.metadata.endswith(".bz2") else open
    fields = ("trace_name", "trace_dt_s", "trace_npts", "trace_P_arrival_sample",
              "trace_P_arrival_time", "trace_eval_P", "trace_P_uncertainty_s")
    with opener(a.metadata, "rt", encoding="utf-8-sig", newline="") as f:
        rows = csv.DictReader(f)
        if not set(fields).issubset(rows.fieldnames or []):
            raise ValueError("Missing official metadata fields")
        count = 0
        for row in rows:
            try:
                sample = Decimal(row["trace_P_arrival_sample"])
                if not sample.is_finite() or sample != sample.to_integral_value():
                    continue
                if not 500 <= sample < 12000:
                    continue
                if Decimal(row["trace_dt_s"]) != Decimal("0.01") or Decimal(row["trace_npts"]) != 12000:
                    continue
            except (InvalidOperation, ValueError, TypeError):
                continue
            if row["trace_eval_P"].strip().lower() != "manual" or not row["trace_name"].strip() or not row["trace_P_arrival_time"].strip():
                continue
            print(json.dumps({k: row[k] for k in fields}))
            count += 1
            if count >= a.limit:
                break

if __name__ == "__main__":
    main()
