"""Prepare one real, independently picked 100 Hz ZNE acceleration window.
Requires ObsPy and NumPy. Input must already be calibrated in m/s².
No resampling, gap filling, inferred picks or automatic unit conversion.
"""
import argparse
import hashlib
import json
from pathlib import Path
import numpy as np
from obspy import read, UTCDateTime

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--components",nargs=3,type=Path,required=True,metavar=("Z","N","E"))
    for name in ("id","source","label-reference","calibration-reference","start","p-utc","s-utc"):
        p.add_argument("--"+name,required=True)
    p.add_argument("--output",type=Path,required=True)
    a=p.parse_args()
    if not all(v.strip() for v in (a.id,a.source,a.label_reference,a.calibration_reference)):
        p.error("Provenance required")
    start=UTCDateTime(a.start)
    picks=[UTCDateTime(v).ns-start.ns for v in (a.p_utc,a.s_utc)]
    if not 0<=picks[0]<picks[1]<=30_000_000_000:
        p.error("Independent picks outside window")
    samples=[round(v/10_000_000) for v in picks]
    if samples[0]>=samples[1]:
        p.error("Picks resolve to same sample")
    rows=[]; hashes=[]; station=None
    for axis,path in zip("ZNE",a.components):
        if not 0<path.stat().st_size<=50_000_000:
            raise ValueError("Invalid input size")
        raw=path.read_bytes()
        hashes.append(hashlib.sha256(raw).hexdigest())
        import io
        stream=read(io.BytesIO(raw),format="MSEED")
        if len(stream)!=1:
            raise ValueError("Expected one contiguous trace")
        tr=stream[0]; st=tr.stats
        if not st.channel.endswith(axis) or st.sampling_rate!=100:
            raise ValueError("Expected geographic ZNE at 100 Hz")
        identity=(st.network,st.station,st.location)
        if station is not None and station!=identity:
            raise ValueError("Station mismatch")
        station=identity
        delta=start.ns-st.starttime.ns
        if delta<0 or delta%10_000_000:
            raise ValueError("Window not aligned to original sample grid")
        offset=delta//10_000_000
        x=tr.data[offset:offset+3001]
        if len(x)!=3001 or np.ma.isMaskedArray(x) or not np.isfinite(x).all():
            raise ValueError("Incomplete or invalid waveform")
        x=x.astype(np.float32)
        if not np.isfinite(x).all() or np.std(x.astype(np.float64))==0:
            raise ValueError("Invalid component")
        rows.append(x)
    if len(set(hashes))!=3:
        raise ValueError("Duplicate components")
    if a.output.suffix!=".npy":
        p.error("Output must end in .npy")
    with a.output.open("xb") as f:
        np.save(f,np.stack(rows),allow_pickle=False)
    record=dict(id=a.id,path=a.output.name,sha256=hashlib.sha256(a.output.read_bytes()).hexdigest(),
        source=a.source,label_reference=a.label_reference,calibration_reference=a.calibration_reference,
        original_sha256=hashes,station=station,start_utc=str(start),units="m/s^2",
        sample_rate_hz=100,component_order="ZNE",p_sample=samples[0],s_sample=samples[1])
    print(json.dumps(record,allow_nan=False))

if __name__=="__main__":
    main()
