"""Export one explicitly selected INSTANCE ground-motion HN trace.
Source: https://doi.org/10.13127/instance/groundmotion.1
Requires h5py and numpy. Never use with counts or velocity volumes.
"""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import h5py
import numpy as np

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("hdf5", type=Path)
    p.add_argument("dataset_path", help="Exact HDF5 dataset path from source metadata")
    p.add_argument("output", type=Path)
    p.add_argument("--channel", required=True, choices=["HN"])
    p.add_argument("--units", required=True, choices=["m/s^2"])
    label = p.add_mutually_exclusive_group(required=True)
    label.add_argument("--p-sample", type=int)
    label.add_argument("--negative-label-reference")
    p.add_argument("--metadata-reference", required=True)
    a = p.parse_args()
    if not a.metadata_reference.strip():
        p.error("Independent metadata reference required")
    with h5py.File(a.hdf5, "r") as f:
        d = f[a.dataset_path]
        if not isinstance(d, h5py.Dataset) or d.shape not in ((3,12000),(12000,3)):
            raise ValueError("Unexpected INSTANCE trace dimensions")
        x = np.asarray(d, dtype=np.float64)
    if x.shape == (3,12000):
        x = x.T
    if not np.isfinite(x).all() or np.max(np.abs(x)) > np.finfo(np.float32).max:
        raise ValueError("Invalid acceleration")
    if a.negative_label_reference is not None and not a.negative_label_reference.strip():
        raise ValueError("Independent negative reference required")
    if a.p_sample is not None and not 500 <= a.p_sample < len(x):
        raise ValueError("P reference outside evaluable interval")
    with a.output.open("x", newline="") as out:
        w = csv.writer(out)
        w.writerow(["elapsed_ns","x_m_s2","y_m_s2","z_m_s2"])
        for i,row in enumerate(x):
            w.writerow([i*10_000_000,*row])
    manifest = dict(source="https://doi.org/10.13127/instance/groundmotion.1",
        volume=a.hdf5.name, dataset_path=a.dataset_path,
        metadata_reference=a.metadata_reference, channel=a.channel,
        units=a.units, sample_rate_hz=100, reference_ns=None if a.p_sample is None else a.p_sample*10_000_000,
        negative_label_reference=a.negative_label_reference,
        label="VERIFIED_NEGATIVE" if a.p_sample is None else "P_ARRIVAL", csv_sha256=hashlib.sha256(a.output.read_bytes()).hexdigest(),
        units_verification="operator declaration; verify against original volume metadata",
        component_order="preserved as stored")
    with a.output.with_suffix(a.output.suffix+".json").open("x") as out:
        json.dump(manifest,out,indent=2)

if __name__ == "__main__":
    main()
