# Automatic experimental band
Default UI selects four corners from actual record rate and length: f1=max(0.05 Hz,2*rate/count), f2=2*f1, f4=min(20 Hz,0.4*rate), f3=0.75*f4. Reject impossible bands. Engineering preset, not an instrument-specific validated passband; manual override remains. Existing response gates still apply. Export records actual corners per segment.
