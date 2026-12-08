# Archive integrity
All ZIP payload entries are hashed incrementally using SHA-256, with a final SHA256SUMS manifest. No full CSV copy is required. The manifest excludes itself and is not digitally signed. Verify after extraction with sha256sum -c SHA256SUMS. The test uses synthetic bytes solely to verify serialization, not as observations.
