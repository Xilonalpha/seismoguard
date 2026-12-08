import json, pathlib, subprocess, sys, urllib.request, calendar, re
import numpy as np
root=pathlib.Path("mseed-reference")
root.mkdir(exist_ok=True)
base="https://raw.githubusercontent.com/FDSN/miniSEED3/b306f6ccb6900afef195ba37c7263568f8531c24/reference-data/"
for suffix in ["int16","int32","float32","float64","steim1","steim2"]:
    stem="reference-sinusoid-"+suffix
    for ext in [".json",".mseed3"]:
        with urllib.request.urlopen(base+stem+ext,timeout=30) as r:
            data=r.read(8000001)
        assert 0<len(data)<=8000000
        (root/(stem+ext)).write_bytes(data)
    expected=[]
    for rec in json.loads((root/(stem+".json")).read_text()):
        m=re.fullmatch(r"(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(?:\.(\d{1,9}))?Z",rec["StartTime"])
        assert m
        import datetime
        t=calendar.timegm(datetime.datetime.fromisoformat(m[1]).timetuple())*10**9+int((m[2] or "").ljust(9,"0"))
        hz=rec["SampleRate"]
        if hz<0: hz=-1/hz
        assert len(rec["Data"])==rec["SampleCount"]
        for i,v in enumerate(rec["Data"]): expected.append((rec["SID"],t+round(i/hz*1e9),hz,v))
    rows=[line.split(",") for line in subprocess.check_output(["java","-jar",sys.argv[1],str(root/(stem+".mseed3"))],text=True).splitlines()]
    assert len(rows)==len(expected)
    for row,(sid,t,hz,v) in zip(rows,expected):
        assert row[0]==sid and int(row[1])==t and float(row[2])==hz
        np.testing.assert_allclose(float(row[3]),v,rtol=1e-6 if suffix=="float32" else 1e-12,atol=0)
    print(suffix,len(rows),"official reference samples matched")
