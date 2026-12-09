"""Extract INSTANCE HN physical-unit windows for evaluate_phasenet.py.
Use only official ground-motion files, never counts. Explicit component order
and dataset group must be verified against the archive before invocation.
"""
import argparse
import csv
import hashlib
import json
from collections import Counter
from pathlib import Path
import h5py
import numpy as np

def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f,"sha256").hexdigest()

def extract(metadata, waveform, output, order, group, limit):
    if sorted(order)!=list("ENZ") or not 1<=limit<=10000:
        raise ValueError("Invalid component order or limit")
    if not metadata.is_file() or not waveform.is_file():
        raise ValueError("Missing source files")
    output.mkdir(parents=True,exist_ok=False)
    metadata_hash=sha(metadata)
    waveform_hash=sha(waveform)
    counts=Counter()
    seen=set()
    events=set()
    with metadata.open(encoding="utf-8-sig",newline="") as f, h5py.File(waveform,"r") as h, (output/"manifest.jsonl").open("x") as manifest:
        reader=csv.DictReader(f)
        fields=[x.lower() for x in reader.fieldnames or []]
        required={"trace_name","trace_channel","trace_deconvolved_units","trace_p_arrival_sample","trace_s_arrival_sample","source_id","station_code","station_network_code"}
        if len(set(fields))!=len(fields) or not required.issubset(fields):
            raise ValueError("Missing or ambiguous INSTANCE metadata")
        reader.fieldnames=fields
        root=h[group]
        if not isinstance(root,h5py.Group):
            raise ValueError("Expected HDF5 group")
        for row in reader:
            counts["examined"]+=1
            if row["trace_channel"]!="HN":
                counts["not_HN"]+=1
                continue
            if (row["trace_deconvolved_units"] or "").strip()!="mps2":
                counts["incompatible_units"]+=1
                continue
            name,event,net,sta=(str(row[k] or "").strip() for k in ("trace_name","source_id","station_network_code","station_code"))
            if not all((name,event,net,sta)) or "/" in name or name in (".","..") or name in seen:
                counts["invalid_or_duplicate_identity"]+=1
                continue
            try:
                p,s=(float(row[k]) for k in ("trace_p_arrival_sample","trace_s_arrival_sample"))
                if not (p.is_integer() and s.is_integer() and 0<=p<s<12000):
                    raise ValueError
                p,s=int(p),int(s)
            except (TypeError,ValueError,OverflowError):
                counts["invalid_picks"]+=1
                continue
            start=p-500
            if start<0 or start+3001>12000 or s>=start+3001:
                counts["picks_outside_window"]+=1
                continue
            if not isinstance(root.get(name,getlink=True),h5py.HardLink):
                counts["missing_or_linked_trace"]+=1
                continue
            ds=root[name]
            if not isinstance(ds,h5py.Dataset) or ds.shape!=(3,12000) or ds.dtype.kind!="f":
                counts["invalid_shape_or_dtype"]+=1
                continue
            x=np.asarray(ds[:,start:start+3001],dtype=np.float32)[[order.index(c) for c in "ZNE"]]
            if not np.isfinite(x).all() or (x.astype(np.float64).std(axis=1)<=0).any():
                counts["invalid_waveform"]+=1
                continue
            ident=f"instance-{counts['accepted']:05d}"
            path=output/(ident+".npy")
            np.save(path,x,allow_pickle=False)
            manifest.write(json.dumps(dict(id=ident,path=path.name,sha256=sha(path),source="https://doi.org/10.13127/instance",label_reference="INGV bulletin via INSTANCE: "+name,event_id=event,station=[net,sta],event_provider="INGV",trace_name=name,source_metadata_sha256=metadata_hash,source_waveform_sha256=waveform_hash,source_component_order=order,source_window_start_sample=start,units="m/s^2",sample_rate_hz=100,component_order="ZNE",p_sample=p-start,s_sample=s-start))+"\n")
            seen.add(name)
            events.add(event)
            counts["accepted"]+=1
            if counts["accepted"]>=limit:
                break
    report=dict(counts=dict(counts),distinct_events=len(events),metadata_sha256=metadata_hash,waveform_sha256=waveform_hash,limitations="Caller must independently verify official physical-unit archive, component order and label provenance. Positive windows only; no phone validation.")
    (output/"extraction-status.json").write_text(json.dumps(report,indent=2))
    if not counts["accepted"]:
        raise ValueError("No eligible waveforms")
    return report

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--metadata",type=Path,required=True)
    p.add_argument("--waveform",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--component-order",required=True)
    p.add_argument("--group",required=True)
    p.add_argument("--limit",type=int,default=100)
    p.add_argument("--confirm-official-physical-units",action="store_true",required=True)
    a=p.parse_args()
    extract(a.metadata,a.waveform,a.output,a.component_order,a.group,a.limit)
