import sys
import numpy as np
from scipy.signal import butter, sosfilt
a = np.loadtxt(sys.argv[1], delimiter=",", skiprows=1)
x = a[:, 0]
assert a.shape == (1024, 6) and np.isfinite(a).all()
f = np.fft.fft(x)
lo = butter(2, 8, fs=100, output="sos")
hi = butter(2, 0.5, fs=100, btype="highpass", output="sos")
for name, actual, expected in [
    ("FFT real", a[:,1], f.real),
    ("FFT imaginary", a[:,2], f.imag),
    ("low pass", a[:,3], sosfilt(lo,x)),
    ("high pass", a[:,4], sosfilt(hi,x)),
    ("cascade", a[:,5], sosfilt(lo,sosfilt(hi,x))),
]:
    error = np.max(np.abs(actual-expected))
    print(f"{name}: max absolute error {error:.12g}")
    np.testing.assert_allclose(actual, expected, rtol=1e-9, atol=1e-9)
