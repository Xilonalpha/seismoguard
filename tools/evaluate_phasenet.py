"""Evaluate pinned PhaseNet on independently labeled, authentic 100 Hz ZNE windows.
Manifest JSONL: id, path (NPY float array 3x3001), sha256, source,
label_reference, p_sample, s_sample. Both picks must be independently supplied.
No fabricated labels, resampling, or automatic acceptance of model scores.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
import numpy as np
import onnxruntime as ort

def evaluate(model, manifest, tolerance):
    session = ort.InferenceSession(str(model), providers=["CPUExecutionProvider"])
    meta = session.get_modelmeta().custom_metadata_map
    prefix = "seiscomp.picker."
    phases = meta[prefix+"phases"].split(",")
    if set(phases) != {"P","S","N"} or len(phases)!=3:
        raise ValueError("Invalid phase metadata")
    if meta[prefix+"componentOrder"]!="ZNE" or float(meta[prefix+"sampleRate"])!=100 or meta[prefix+"windowLength"]!="3001":
        raise ValueError("Incompatible model")
    norm = meta[prefix+"normalization"]
    if norm not in ("peak","std"):
        raise ValueError("Unsupported normalization")
    seen_ids, seen_hashes = set(), set()
    rows = []
    for line in manifest.read_text().splitlines():
        if not line.strip():
            continue
        item=json.loads(line)
        if not all(isinstance(item[k],str) and item[k].strip() for k in ("id","source","label_reference")):
            raise ValueError("Missing provenance")
        path=(manifest.parent/item["path"]).resolve()
        if not path.is_relative_to(manifest.parent.resolve()) or path.stat().st_size>100000:
            raise ValueError("Invalid input path or size")
        raw=path.read_bytes()
        digest=hashlib.sha256(raw).hexdigest()
        if digest!=item["sha256"] or digest in seen_hashes or item["id"] in seen_ids:
            raise ValueError("Invalid or duplicate record")
        seen_ids.add(item["id"]); seen_hashes.add(digest)
        x=np.load(io.BytesIO(raw),allow_pickle=False)
        if x.shape!=(3,3001) or x.dtype.kind!="f" or not np.isfinite(x).all():
            raise ValueError("Invalid waveform")
        p,s=item["p_sample"],item["s_sample"]
        if type(p)!=int or type(s)!=int or not 0<=p<s<3001:
            raise ValueError("Invalid independent picks")
        x=x.astype(np.float64)
        x-=x.mean(axis=1,keepdims=True)
        scale=np.max(np.abs(x),axis=1,keepdims=True) if norm=="peak" else x.std(axis=1,ddof=1,keepdims=True)
        if not np.isfinite(scale).all() or (scale<=0).any():
            raise ValueError("Invalid normalization")
        y=session.run(None,{session.get_inputs()[0].name:(x/scale).astype(np.float32)[None]})[0]
        if y.shape!=(1,3,3001) or not np.isfinite(y).all() or ((y<0)|(y>1)).any():
            raise ValueError("Invalid output")
        row={"id":item["id"],"source":item["source"],"label_reference":item["label_reference"],"sha256":digest}
        row["event_id"]=item.get("event_id")
        row["station"]=item.get("station")
        row["event_provider"]=item.get("event_provider")
        for phase,ref in (("P",p),("S",s)):
            scores=y[0,phases.index(phase)]
            index=int(scores.argmax())
            row[phase]={"reference_sample":ref,"peak_sample":index,"score":float(scores[index]),"signed_error_s":(index-ref)/100,"within_tolerance":abs(index-ref)<=tolerance*100}
        rows.append(row)
    if not rows:
        raise ValueError("No independently labeled waveforms")
    events={r["event_id"] for r in rows if r["event_id"]}
    event_metrics={}
    for event in sorted(events):
        subset=[r for r in rows if r["event_id"]==event]
        event_metrics[event]={"count":len(subset),"mae_s":{p:float(np.mean([abs(r[p]["signed_error_s"]) for r in subset])) for p in ("P","S")}}
    return {"distinct_labeled_events":len(events),"windows_without_event_id":sum(not r["event_id"] for r in rows),"event_metrics":event_metrics,"model_sha256":hashlib.sha256(model.read_bytes()).hexdigest(),"tolerance_s":tolerance,"count":len(rows),"metrics":{p:{"within_tolerance_fraction":sum(r[p]["within_tolerance"] for r in rows)/len(rows),"mae_s":float(np.mean([abs(r[p]["signed_error_s"]) for r in rows]))} for p in ("P","S")},"records":rows,"limitations":"Positive-window peak timing only; not false alarm rate, operational warning performance, or phone-domain validation."}

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model",type=Path,required=True)
    parser.add_argument("--manifest",type=Path,required=True)
    parser.add_argument("--tolerance",type=float,required=True)
    parser.add_argument("--output",type=Path,required=True)
    args=parser.parse_args()
    if not np.isfinite(args.tolerance) or not 0<args.tolerance<=30:
        parser.error("Invalid tolerance")
    result=evaluate(args.model,args.manifest,args.tolerance)
    with args.output.open("x") as f:
        json.dump(result,f,indent=2,allow_nan=False)
