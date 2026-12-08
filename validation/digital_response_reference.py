import sys
import numpy as np
from scipy.signal import freqz
a=np.loadtxt(sys.argv[1],delimiter=",")
assert a.shape==(2052,4) and np.isfinite(a).all()
cases=[([.25,.5,.25],[1],2),([.2,.1],[1,-.6,.12],1.5),([.1,.4,.4,.1],[1],1),([.1,.2,.4,.2,.1],[1],1)]
for j,(b,d,gain) in enumerate(cases):
    r=a[a[:,0]==j]
    f=np.arange(513)/16
    np.testing.assert_array_equal(r[:,1],f)
    _,h=freqz(b,d,worN=f,fs=64)
    actual=r[:,2]+1j*r[:,3]
    np.testing.assert_allclose(actual,gain*h,rtol=1e-10,atol=1e-10)
    print(j,"max complex error",np.max(np.abs(actual-gain*h)))
