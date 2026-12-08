# Analog response reference
Compare 512 complex coefficients of a deterministic first-order analog pole-zero stage with ObsPy paz_to_freq_resp. This is a mathematical fixture, not a real station. It tests radians/second convention only; not full evalresp, digital stages, decimation or waveform reconstruction. Tolerance 1e-10 is an engineering gate. Results pending CI.
