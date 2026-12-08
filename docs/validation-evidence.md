# Scientific validation evidence — 2026-12-08

Commit 3505fd2e7d403ce134b34d3f30ff0cf1f6918278.

- Real EarthScope IU.ANMO.00.BHZ: 12,000 samples, exact values, rates and physical-record timestamps against ObsPy. Merged trace timestamps differ by 0–1000 ns. Run https://github.com/Xilonalpha/seismoguard/actions/runs/47998120037
- MiniSEED 2: six encodings, 24,576 deterministic samples and timestamps.
- Official FDSN MiniSEED 3: INT16 220, INT32 500, FLOAT32 500, FLOAT64 500, STEIM1 500, STEIM2 499; total 2719. Run https://github.com/Xilonalpha/seismoguard/actions/runs/47998119960
- Analog and digital response reference: https://github.com/Xilonalpha/seismoguard/actions/runs/47998119940
- FFT and causal filters: https://github.com/Xilonalpha/seismoguard/actions/runs/47998119917

These results validate the tested decoding and numerical cases, not earthquake detection, complete instrument calibration, absolute clock accuracy, or Android device operation. Android workflow for this revision was still running when recorded.
