"""Synthetic fixtures for software tests only, not seismic observations."""
import csv
import json
import tempfile
import unittest
from pathlib import Path
import h5py
import numpy as np
from extract_instance_windows import extract, sha

class ExtractionTest(unittest.TestCase):
    def test_extract_and_reject(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            meta=root/"metadata.csv"
            wave=root/"wave.h5"
            t=np.arange(12000,dtype=np.float32)
            x=np.stack((t,2*t,3*t))
            with h5py.File(wave,"w") as h:
                g=h.create_group("data")
                for name in ("valid","counts","late","bad","constant"):
                    g[name]=x if name!="constant" else np.zeros_like(x)
                g["bad"][0,600]=np.nan
            with meta.open("w",newline="") as f:
                w=csv.writer(f)
                w.writerow(["trace_name","trace_channel","trace_deconvolved_units","trace_P_arrival_sample","trace_S_arrival_sample","source_id","station_code","station_network_code"])
                for name,unit,p,s in [("valid","mps2",1000,2000),("valid","mps2",1000,2000),("counts","counts",1000,2000),("late","mps2",11900,11999),("bad","mps2",1000,2000),("constant","mps2",1000,2000),("missing","mps2",1000,2000)]:
                    w.writerow([name,"HN",unit,p,s,"e1","s1","IV"])
            out=root/"output"
            result=extract(meta,wave,out,"ENZ","data",10)
            self.assertEqual(result["counts"]["accepted"],1)
            for reason in ("incompatible_units","invalid_or_duplicate_identity","picks_outside_window","missing_or_linked_trace"):
                self.assertEqual(result["counts"][reason],1)
            self.assertEqual(result["counts"]["invalid_waveform"],2)
            record=json.loads((out/"manifest.jsonl").read_text())
            self.assertEqual((record["p_sample"],record["s_sample"]),(500,1500))
            path=out/record["path"]
            self.assertEqual(record["sha256"],sha(path))
            np.testing.assert_array_equal(np.load(path,allow_pickle=False),x[[2,1,0],500:3501])

if __name__=="__main__":
    unittest.main()
