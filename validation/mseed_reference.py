import pathlib, subprocess, sys
import numpy as np
from obspy import Trace, UTCDateTime, read
root = pathlib.Path("mseed-reference")
root.mkdir(exist_ok=True)
for encoding, dtype in [("INT16",np.int16),("INT32",np.int32),("FLOAT32",np.float32),("FLOAT64",np.float64),("STEIM1",np.int32),("STEIM2",np.int32)]:
    x = ((np.arange(4096,dtype=np.int64)*37)%2001-1000).astype(dtype)
    if np.issubdtype(dtype,np.floating): x=x/8
    tr=Trace(x,header=dict(network="XX",station="TEST",location="00",channel="BHZ",sampling_rate=40,starttime=UTCDateTime("2020-02-29T12:34:56.123456")))
    path=root/(encoding+".mseed")
    tr.write(str(path),format="MSEED",encoding=encoding,reclen=512,byteorder=">")
    ref=read(str(path))
    assert len(ref)==1
    lines=subprocess.check_output(["java","-jar",sys.argv[1],str(path)],text=True).splitlines()
    rows=[line.split(",") for line in lines]
    assert len(rows)==len(x)
    assert all(r[0]=="FDSN:XX_TEST_00_B_H_Z" and float(r[2])==40 for r in rows)
    np.testing.assert_array_equal([float(r[3]) for r in rows],ref[0].data)
    np.testing.assert_array_equal([int(r[1]) for r in rows],ref[0].stats.starttime.ns+np.arange(len(x),dtype=np.int64)*25000000)
    print(encoding, len(rows), "samples and timestamps matched")
