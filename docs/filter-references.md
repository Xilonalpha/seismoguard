# Filter references

W3C Audio EQ Cookbook: https://www.w3.org/TR/audio-eq-cookbook/ — normalized low/high-pass biquad coefficients.
Stanford analog filter notes: https://theory.stanford.edu/~blynn/sound/analog.html — Butterworth Q=1/sqrt(2).
FilteredMotion uses linear interpolation and a conservative interval gate; causal zero-state filtering has startup transients and phase delay. Never use filtered output as raw data or validated arrival picks.
