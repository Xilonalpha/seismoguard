"""Build the external replay TSV from exported CSV provenance sidecars."""
import argparse
import csv
import hashlib
import json
from pathlib import Path

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("directory", type=Path)
    a = p.parse_args()
    root = a.directory.resolve()
    rows = []
    hashes = set()
    ids = set()
    for sidecar in sorted(root.glob("*.csv.json")):
        m = json.loads(sidecar.read_text(encoding="utf-8"))
        waveform = sidecar.with_suffix("")
        if waveform.resolve().parent != root or not waveform.is_file():
            raise ValueError(f"Missing or external waveform: {waveform}")
        if not 0 < waveform.stat().st_size <= 52_000_000:
            raise ValueError("Invalid waveform size")
        digest = hashlib.sha256(waveform.read_bytes()).hexdigest()
        if digest != m["csv_sha256"] or digest in hashes:
            raise ValueError("Checksum mismatch or duplicate waveform")
        if m["units"] != "m/s^2":
            raise ValueError("Incompatible units")
        if m["source"] == "https://doi.org/10.13127/instance/groundmotion.1":
            if m["channel"] != "HN" or m["sample_rate_hz"] != 100:
                raise ValueError("Incompatible INSTANCE channel")
            identity = "INSTANCE:" + m["volume"] + ":" + m["dataset_path"]
        elif m["source"] == "https://doi.org/10.22002/h2f92-ejv09":
            if (m["original_units"] != "g" or m["conversion_factor"] != 9.8
                    or not 2 <= m["sample_rate_hz"] <= 2000
                    or len(m["channels"]) != 3 or len(set(m["channels"])) != 3
                    or len(m["original_sha256"]) != 3
                    or not m["station"].strip() or not m["start_utc"].strip()):
                raise ValueError("Incompatible CSN provenance")
            identity = "CSN:" + m["station"] + ":" + m["start_utc"] + ":" + ",".join(sorted(m["channels"]))
        else:
            raise ValueError("Unsupported source")
        with waveform.open(encoding="utf-8", newline="") as f:
            reader = csv.reader(f)
            if next(reader, None) != ["elapsed_ns","x_m_s2","y_m_s2","z_m_s2"]:
                raise ValueError("Invalid waveform header")
            last = None
            first = None
            for row in reader:
                if len(row) != 4:
                    raise ValueError("Invalid waveform row")
                t = int(row[0])
                if first is None:
                    first = t
                if t < 0 or (last is not None and not 0 < t-last <= 500_000_000):
                    raise ValueError("Invalid waveform timestamps")
                last = t
            if first is None or last-first <= 5_000_000_000:
                raise ValueError("Insufficient waveform duration")
        reference = m["reference_ns"]
        if m["label"] == "P_ARRIVAL":
            if type(reference) is not int or not first + 5_000_000_000 <= reference <= last:
                raise ValueError("Invalid reference")
        elif m["label"] == "VERIFIED_NEGATIVE":
            if reference is not None or not str(m.get("negative_label_reference", "")).strip():
                raise ValueError("Independent negative label reference required")
        else:
            raise ValueError("Unsupported label")
        source = m["source"] + " | " + m["metadata_reference"]
        if m["label"] == "VERIFIED_NEGATIVE":
            source += " | negative label: " + m["negative_label_reference"]
        row = [identity, source, m["label"], str(reference) if reference is not None else "", waveform.name, digest]
        if identity in ids or any((not v.strip() and i != 3) or any(c in v for c in "\t\r\n") for i,v in enumerate(row)):
            raise ValueError("Duplicate identity or invalid manifest field")
        hashes.add(digest)
        ids.add(identity)
        rows.append(row)
    if not rows:
        raise ValueError("No exported waveforms found")
    with (root / "replay.tsv").open("x", encoding="utf-8", newline="") as out:
        w = csv.writer(out, delimiter="\t", lineterminator="\n", quoting=csv.QUOTE_NONE)
        w.writerow(["id","source","label","reference_ns","filename","sha256"])
        w.writerows(rows)
    print(f"Manifest created: {len(rows)} records; positive={sum(r[2] == 'P_ARRIVAL' for r in rows)}, negative={sum(r[2] == 'VERIFIED_NEGATIVE' for r in rows)}")

if __name__ == "__main__":
    main()
