# V48 — release gate (experimental debug build)
Upload the entire project including .github to a GitHub repository. Run Android validation and debug APK in Actions. Download SeismoGuard-debug only after a successful run. This is not a production release.

Record device model, Android version, build commit, test UTC time, permissions, and observed results. Mark each test PASS, FAIL or NOT RUN; attach logs without private coordinates or keys.

- Fresh install and launch; deny and grant location and notifications separately.
- Start and stop monitoring; verify foreground notification and no sensor updates after stop.
- Keep phone stationary, then perform a controlled non-seismic movement. Verify raw recording timestamps and export. Do not label this an earthquake.
- Complete six-face calibration; restart and verify persistence; cancel a second calibration and verify previous profile remains intact.
- On two devices on the same LAN, pair explicitly, send signed observations, verify acknowledgement and duplicate rejection. Disconnect and reconnect to test retry.
- Refresh catalogs; test offline failure and stale data presentation.
- Verify no experimental candidate is represented as an official emergency warning.
- For scientific validation, compare timestamped real recordings with independent reference station data, documenting clock uncertainty and instrument response. Do not infer detection accuracy from a single event.

Release blocked until Android build, device tests, scientific validation and applicable Play policy checks are complete. SDK 34 is retained for debug compatibility, not asserted to meet current Play submission requirements.
