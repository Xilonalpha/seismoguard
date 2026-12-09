"""Audit local official INSTANCE metadata without downloading waveforms.
No inferred labels or assumed physical units. Reports eligible HN records only.
"""
import argparse
import csv
import hashlib
import json
import math
from collections import Counter
from pathlib import Path

def audit(path):
    counts=Counter()
    events=set()
    stations=set()
    with path.open(encoding="utf-8-sig",newline="") as stream:
        rows=csv.DictReader(stream)
        # Original INSTANCE uses uppercase P/S in phase column names.
        fields=rows.fieldnames or []
        if len(set(f.lower() for f in fields))!=len(fields):
            raise ValueError("Ambiguous metadata columns")
        rows.fieldnames=[f.lower() for f in fields]
        required={"trace_channel","trace_p_arrival_sample","trace_s_arrival_sample","source_id","station_code","station_network_code"}
        missing=required-set(rows.fieldnames or [])
        if missing:
            raise ValueError("Missing official metadata columns: "+", ".join(sorted(missing)))
        for row in rows:
            counts["total"]+=1
            if (row["trace_channel"] or "").strip()!="HN":
                counts["not_HN"]+=1
                continue
            counts["HN"]+=1
            try:
                p=float(row["trace_p_arrival_sample"])
                s=float(row["trace_s_arrival_sample"])
                if not (math.isfinite(p) and math.isfinite(s) and p.is_integer() and s.is_integer() and 0<=p<s):
                    raise ValueError
            except (ValueError,TypeError):
                counts["invalid_or_missing_picks"]+=1
                continue
            event=(row["source_id"] or "").strip()
            station=((row["station_network_code"] or "").strip(),(row["station_code"] or "").strip())
            if not event or not all(station):
                counts["missing_identity"]+=1
                continue
            counts["eligible_metadata"]+=1
            events.add(event)
            stations.add(station)
    digest=hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda:stream.read(1024*1024),b""):
            digest.update(chunk)
    return {"source":"https://www.pi.ingv.it/banche-dati/instance/",
            "metadata_sha256":digest.hexdigest(),"counts":dict(counts),
            "distinct_eligible_events":len(events),"distinct_eligible_stations":len(stations),
            "limitations":"Metadata screening only; waveform units, rate, orientation, bounds, quality and label provenance must be verified before model evaluation."}

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("metadata",type=Path)
    parser.add_argument("--output",type=Path,required=True)
    args=parser.parse_args()
    result=audit(args.metadata)
    with args.output.open("x",encoding="utf-8") as stream:
        json.dump(result,stream,indent=2,allow_nan=False)
