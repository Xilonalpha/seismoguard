"""Retrieve official CESMD record metadata for explicit event identifiers.
API: https://www.strongmotioncenter.org/wserv/records/documentation/
Metadata is not waveform data or an independent P arrival annotation.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlencode
from urllib.request import urlopen

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("eventid")
    p.add_argument("output", type=Path)
    a = p.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9]{3,40}", a.eventid):
        p.error("Supply one official event identifier")
    url = "https://www.strongmotioncenter.org/wserv/records/query?" + urlencode({
        "eventid": a.eventid, "rettype": "metadata", "format": "json",
        "groupby": "station", "nodata": 404})
    with urlopen(url, timeout=60) as response:
        payload = response.read(16_000_001)
    if len(payload) > 16_000_000:
        raise ValueError("Metadata response exceeds limit")
    data = json.loads(payload)
    if not isinstance(data, dict) or str(data.get("status")) != "200":
        raise ValueError("Unexpected CESMD response")
    with a.output.open("xb") as f:
        f.write(payload)
    with a.output.with_suffix(a.output.suffix + ".json").open("x") as f:
        json.dump({"source": url, "sha256": hashlib.sha256(payload).hexdigest(),
                   "kind": "record_metadata", "eventid": a.eventid}, f, indent=2)
    print("Metadata saved; no waveform or P reference inferred.")

if __name__ == "__main__":
    main()
