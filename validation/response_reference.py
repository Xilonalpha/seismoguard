import sys
import numpy as np
from obspy.signal.invsim import paz_to_freq_resp
a=np.loadtxt(sys.argv[1],delimiter=",")
assert a.shape==(512,3)
h,f=paz_to_freq_resp([-2*np.pi+0j],[0j],2.0,1/64,2048,freq=True)
np.testing.assert_allclose(a[:,0],f[1:513],rtol=0,atol=1e-12)
np.testing.assert_allclose(a[:,1]+1j*a[:,2],h[1:513],rtol=1e-10,atol=1e-10)
print("512 complex analog response coefficients matched ObsPy")
