# SCEDC PhaseNet benchmark — 2026-12-09

Run: https://github.com/Xilonalpha/seismoguard/actions/runs/48240997584
Artifact: https://github.com/Xilonalpha/seismoguard/actions/runs/48240997584/artifacts/16254473109
Artifact SHA256: bfa3fc8aba11ee2f7721b4fe976a64c76cd0ece479a7abdc65e8b7c0d65363ee
Model SHA256: d8f6632e902d0a5efa2ecab6bac604be26546290cb37cdbdd2678fd4e5939a02

Historical UTC interval: 2026-12-01 to 2026-12-02. Four accepted windows in 44 attempts. All four reference the same SCEDC event 41584152. The original report was inspected from the downloaded artifact.

| Window | P signed error (s) | S signed error (s) | P score | S score |
|---|---:|---:|---:|---:|
| 0000 | 0.01 | 0.07 | 0.955874 | 0.573117 |
| 0001 | 0.06 | 0.02 | 0.956650 | 0.848127 |
| 0002 | 0.01 | 0.14 | 0.927732 | 0.302209 |
| 0003 | 0.01 | -0.02 | 0.943961 | 0.615575 |

P MAE 0.0225 s; S MAE 0.0625 s. Four of four peaks for each phase within the configured 0.5 s tolerance.

This is retrospective peak timing on selected positive windows, not a causal alert benchmark. Scores are not calibrated probabilities. One S peak scores only 0.3022. No negative windows, no false alarm rate, no phone-domain validation, no event-level generalization or operational lead time established. Next experiments must include independent events, regions, negative windows and causal replay. Raw artifact expires on 2026-12-16; preserve it separately.
