"""Caltech CSN SAC export. Requires obspy and numpy.
Source: https://doi.org/10.22002/h2f92-ejv09
Only use original CSN acceleration files documented in g.
"""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import numpy as np
from obspy import read, UTCDateTime

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("components", nargs=3, type=Path)
    p.add_argument("--output", required=True, type=Path)
    p.add_argument("--metadata-reference", required=True)
    label = p.add_mutually_exclusive_group(required=True)
    label.add_argument("--p-utc")
    label.add_argument("--negative-label-reference")
    a = p.parse_args()
    if not a.metadata_reference.strip():
        p.error("Original source reference required")
    traces = []
    hashes = []
    for path in a.components:
        raw = path.read_bytes()
        if not 0 < len(raw) <= 10_000_000:
            raise ValueError("Invalid SAC size")
        import io
        stream = read(io.BytesIO(raw), format="SAC")
        if len(stream) != 1:
            raise ValueError("Expected one component")
        traces.append(stream[0])
        hashes.append(hashlib.sha256(raw).hexdigest())
    t = traces[0].stats
    if not t.station or len({x.stats.channel for x in traces}) != 3 or any(not x.stats.channel for x in traces):
        raise ValueError("Three distinct named components required")
    for x in traces:
        s = x.stats
        if (s.network,s.station,s.location,s.starttime,s.sampling_rate,s.npts) != (t.network,t.station,t.location,t.starttime,t.sampling_rate,t.npts):
            raise ValueError("Components not synchronized")
    if not 2 <= t.sampling_rate <= 2000 or not 2 <= t.npts <= 200000:
        raise ValueError("Unsupported sampling")
    times = np.rint(np.arange(t.npts)*1e9/t.sampling_rate).astype(np.int64)
    if times[-1] <= 5_000_000_000:
        raise ValueError("Insufficient warmup")
    data = np.column_stack([x.data for x in traces]).astype(np.float64)*9.8
    if not np.isfinite(data).all() or np.max(np.abs(data)) > np.finfo(np.float32).max:
        raise ValueError("Invalid acceleration")
    ref = None if a.p_utc is None else UTCDateTime(a.p_utc).ns-t.starttime.ns
    if ref is not None and not 5_000_000_000 <= ref <= times[-1]:
        raise ValueError("Reference outside evaluation interval")
    if ref is None and not a.negative_label_reference.strip():
        raise ValueError("Independent negative label required")
    with a.output.open("x", newline="") as out:
        w = csv.writer(out)
        w.writerow(["elapsed_ns","x_m_s2","y_m_s2","z_m_s2"])
        w.writerows((int(n),*row) for n,row in zip(times,data))
    m = dict(source="https://doi.org/10.22002/h2f92-ejv09",
        metadata_reference=a.metadata_reference, station=t.station,
        start_utc=str(t.starttime), channels=[x.stats.channel for x in traces],
        original_sha256=hashes, units="m/s^2", original_units="g",
        conversion_factor=9.8, sample_rate_hz=t.sampling_rate,
        reference_ns=ref, label="P_ARRIVAL" if ref is not None else "VERIFIED_NEGATIVE",
        negative_label_reference=a.negative_label_reference,
        csv_sha256=hashlib.sha256(a.output.read_bytes()).hexdigest())
    with a.output.with_suffix(a.output.suffix+".json").open("x") as out:
        json.dump(m,out,indent=2)

if __name__ == "__main__":
    main()
