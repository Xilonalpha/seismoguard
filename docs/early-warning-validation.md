# Early warning validation protocol

Status: experimental; no validated earthquake warning capability.

## Data provenance
Candidate public datasets: STEAD (https://github.com/smousavi05/STEAD), INSTANCE (https://doi.org/10.5194/essd-13-5509-2021). Record dataset version, license, checksum, station, event, channel units, sampling rate and annotated arrival provenance before use. These sources have not yet been imported or verified in this repository.

Professional instrument waveforms and smartphone acceleration must be evaluated separately. Do not treat velocity or digital counts as acceleration without documented instrument response and conversion. Include independently labeled smartphone recordings of ordinary activity and earthquakes before claiming phone performance.

## Replay
Replay in timestamp order, using only samples available at each decision. Preserve gaps, reset detector between independent records, and retain missing metadata as missing. Split by earthquake and station before tuning; keep final test data isolated.

## Metrics
Report detection recall, false detections per monitored hour on labeled negative recordings, missed events, and signed detection delay relative to independently annotated P arrival. Report sample counts, coverage and uncertainty. Define matching tolerance before evaluation; match at most one detection to each reference arrival. Report unmatched detections separately. Do not interpret an energy onset as a confirmed P phase.

## Network evaluation
Measure sensor-to-server, association and server-to-client latency separately. Evaluate geographically distributed stations, clock uncertainty, replay protection, packet loss and disconnected operation. Report warning lead time relative to independently measured shaking onset at the receiving site, including zero and negative lead times.

## Release gate
No public earthquake warning claim until independent smartphone validation, false alarm evaluation, end-to-end network tests and explicit safety review are complete. Existing vibration notifications remain distinct from earthquake warnings.
