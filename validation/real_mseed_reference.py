import hashlib, pathlib, subprocess, sys, urllib.request
import numpy as np
from obspy import read
root=pathlib.Path("real-reference")
root.mkdir(exist_ok=True)
url="https://service.earthscope.org/fdsnws/dataselect/1/query?net=IU&sta=ANMO&loc=00&cha=BHZ&start=2010-02-27T06:30:00&end=2010-02-27T06:40:00&nodata=404"
with urllib.request.urlopen(url,timeout=60) as response:
    raw=response.read(8000001)
assert 0<len(raw)<=8000000
path=root/"ANMO.mseed"
path.write_bytes(raw)
(root/"source.txt").write_text(url+"\nSHA256 "+hashlib.sha256(raw).hexdigest()+"\n")
ref=read(str(path))
expected={}
for tr in ref:
    assert tr.id=="IU.ANMO.00.BHZ"
    for i,v in enumerate(tr.data):
        t=tr.stats.starttime.ns+round(i*1e9/tr.stats.sampling_rate)
        assert t not in expected, "overlap in reference"
        expected[t]=(float(tr.stats.sampling_rate),float(v))
lines=subprocess.check_output(["java","-jar",sys.argv[1],str(path)],text=True).splitlines()
actual={}
for line in lines:
    sid,t,hz,v=line.split(",")
    assert sid=="FDSN:IU_ANMO_00_B_H_Z"
    t=int(t)
    assert t not in actual,"overlap in decoder"
    actual[t]=(float(hz),float(v))
assert len(expected)>100
if actual.keys()!=expected.keys():
    a=sorted(actual); e=sorted(expected)
    print("counts",len(a),len(e),"first",a[:5],e[:5],"last",a[-5:],e[-5:])
    print("first unmatched actual",sorted(actual.keys()-expected.keys())[:10])
    print("first unmatched expected",sorted(expected.keys()-actual.keys())[:10])
    if len(a)==len(e):
        delta=np.array(a,dtype=np.int64)-np.array(e,dtype=np.int64)
        print("timestamp delta ns min/max",delta.min(),delta.max())
    raise AssertionError("timestamp mismatch")
for t in expected:
    np.testing.assert_array_equal(actual[t],expected[t])
print("Real observations matched:",len(expected))
