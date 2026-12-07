# Spectral analysis references

- https://github.com/obspy/obspy/blob/master/obspy/core/stream.py — gap handling.
- https://github.com/obspy/obspy/blob/master/obspy/signal/spectral_estimation.py — explicit handling of gappy windows.
- https://github.com/obspy/obspy/blob/master/obspy/imaging/spectrogram.py — windowed time-frequency visualization.

SeismoGuard uses its existing Kotlin FFT, not copied Python code. The latest 128-point spectral window is interpolated on a median-interval grid only when intersecting sample intervals are within 0.5–1.5 times the median. This is a conservative engineering heuristic, not a validated instrument specification. The mean acquisition rate remains separate. No synthetic measurements are presented to users; deterministic signals are used only in tests.
