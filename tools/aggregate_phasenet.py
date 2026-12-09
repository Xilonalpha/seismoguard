"""Aggregate positive-window reports; never count identical arrays twice."""
import argparse
import json
from pathlib import Path
from statistics import mean

def aggregate(root):
    reports=sorted(root.glob("*/report.json"))
    unique={}
    conflicts=set()
    models=set()
    tolerances=set()
    duplicates=0
    providers={}
    for folder in sorted(p for p in root.iterdir() if p.is_dir()):
        status=folder/"acquisition-status.json"
        providers[folder.name]={"acquisition":json.loads(status.read_text()) if status.exists() else None,"evaluated":(folder/"report.json").exists()}
    for path in reports:
        report=json.loads(path.read_text())
        models.add(report["model_sha256"])
        tolerances.add(report["tolerance_s"])
        for row in report["records"]:
            key=row["sha256"]
            if key in unique:
                duplicates+=1
                if any(row[p]!=unique[key][p] for p in ("P","S")):
                    conflicts.add(key)
            else:
                unique[key]=row
    if len(models)>1 or len(tolerances)>1:
        raise ValueError("Incompatible model or tolerance across reports")
    rows=[row for key,row in unique.items() if key not in conflicts]
    return {"providers":providers,"reports":len(reports),"unique_exact_arrays":len(rows),
            "duplicate_records":duplicates,"conflicting_arrays":sorted(conflicts),
            "model_sha256":next(iter(models),None),"tolerance_s":next(iter(tolerances),None),
            "metrics":{p:{"mae_s":mean(abs(r[p]["signed_error_s"]) for r in rows),
                          "within_tolerance_fraction":mean(r[p]["within_tolerance"] for r in rows)}
                       for p in ("P","S")} if rows else None,
            "limitations":"Exact array deduplication only; overlapping windows and cross-catalog event aliases may remain. No independent event count, false alarm rate or phone validation."}

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root",type=Path)
    parser.add_argument("output",type=Path)
    args=parser.parse_args()
    args.output.write_text(json.dumps(aggregate(args.root),indent=2,allow_nan=False))
