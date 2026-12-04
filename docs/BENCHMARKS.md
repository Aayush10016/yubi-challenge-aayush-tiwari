# Benchmark & Scaling Results

All numbers below come from controlled synthetic market runs retained under `docs/evidence/` (seeds `42–46`, 180 bonds per seed in normal and stress regimes). Entries in the summary table report `mean ± sample standard deviation` across `n = 5` seeds at nominal 90% coverage (`alpha = 0.10`), with price errors per 100 face and spread errors in basis points. Coverage is raw interval coverage prior to production abstention.

## Five-Seed Accuracy & Coverage (90% Nominal)

| Scenario | Model | Spread MAE (bp) | Price MAE | Price Coverage | Mean Width | Abstention |
|---|---|---:|---:|---:|---:|---:|
| Normal | `last-trade` | 10.6150 ± 0.3566 | 0.6306 ± 0.0301 | 0.9311 ± 0.0250 | 3.1443 ± 0.3197 | 0.1711 ± 0.0209 |
| Normal | `median` | 11.3462 ± 1.3636 | 0.6754 ± 0.0964 | 0.9700 ± 0.0178 | 3.6985 ± 0.6955 | 0.1711 ± 0.0209 |
| Normal | `shrinkage` | 24.2407 ± 2.2228 | 1.4861 ± 0.2126 | 0.9044 ± 0.0198 | 6.4541 ± 0.9319 | 0.1711 ± 0.0209 |
| Normal | `ridge` | 6.9447 ± 0.8976 | 0.4144 ± 0.0566 | 0.9867 ± 0.0238 | 2.9753 ± 0.5300 | 0.1711 ± 0.0209 |
| Normal | `knn` | 17.5655 ± 0.9819 | 1.0332 ± 0.0265 | 0.9511 ± 0.0186 | 4.9634 ± 0.1487 | 0.1711 ± 0.0209 |
| Stress | `last-trade` | 218.8204 ± 6.3441 | 11.3925 ± 0.6905 | 0.1256 ± 0.0285 | 3.3535 ± 0.3077 | 1.0000 ± 0.0000 |
| Stress | `median` | 243.7817 ± 8.7274 | 12.7162 ± 0.8652 | 0.0022 ± 0.0030 | 3.7376 ± 0.2271 | 1.0000 ± 0.0000 |
| Stress | `shrinkage` | 179.7938 ± 6.1617 | 8.9631 ± 0.6196 | 0.0011 ± 0.0025 | 5.8009 ± 0.4500 | 1.0000 ± 0.0000 |
| Stress | `ridge` | 172.3560 ± 4.5954 | 8.5948 ± 0.5299 | 0.0000 ± 0.0000 | 2.5522 ± 0.1899 | 1.0000 ± 0.0000 |
| Stress | `knn` | 176.3771 ± 4.4873 | 8.7480 ± 0.5189 | 0.0022 ± 0.0030 | 4.4169 ± 0.5756 | 1.0000 ± 0.0000 |

Chronological validation selects `ridge` on all seeds. Under the liquidity/rating stress regime, raw conformal coverage drops to zero because calibration exchangeability breaks, and the prequential residual CUSUM gate forces 100% abstention (`DRIFT_RECALIBRATION_REQUIRED`) across all five seeds. Accepted coverage is `null` in JSON whenever zero bonds are accepted. Full 80%/90%/95% metrics, per-bucket coverage, Winkler/pinball scores, and ECE are stored in `docs/evidence/results.json`.

## Execution Environment & Container Timings

- **Host:** Intel Core i5-11300H (8 logical processors), Windows 11 / Docker Desktop WSL2, ~3.7 GiB container memory.
- **Runtime:** Eclipse Temurin `17.0.17+10` (Linux amd64, 4 active processors, `-Xms32m -Xmx384m -XX:+UseSerialGC`).
- **Cold `make run` (no layer cache, network disabled):** **33s** total (21s build + 12s runtime; **9.79s** application pipeline).
- **Full scale `make run-full` (1,800 bonds, 10 experiments, cached layers):** **78s** total (12s build + 66s runtime; **64.48s** application pipeline).

## Latency & Throughput

From `docs/evidence/benchmarks.json` (after warmup):

- **Single valuation latency (µs):** `p50 = 18.37`, `p95 = 28.09`, `p99 = 46.14`
- **10,000-request batch latency (ms, 4 threads, 7 repeats over the 180-bond universe):** `p50 = 82.80`, `p95 = 97.44`, `p99 = 97.44`
- **Cached cash-flow pricing throughput:** `6,051,941` prices/s (`double`) and `9,142` prices/s (`DECIMAL128`)

## Matched 1x vs. 10x Scaling (Seed 42, Normal)

| Bonds | Ledger Facts | Generation (s) | Features + Fit (s) | Batch (s) | Accepted |
|---:|---:|---:|---:|---:|---:|
| 180 | 1,651 | 0.1105 | 0.5074 | 0.0271 | 146 |
| 1,800 | 15,957 | 0.0740 | 2.4391 | 0.0987 | 1,705 |

In `docs/evidence/scaling.json`, the prequential monitor records `3/57` nominal misses at 1x and `66/594` at 10x; neither crosses the sample-size-aware `log(N / 0.01)` CUSUM boundary. Snapshot indexing and cached kNN candidate vectors eliminate repeated ledger scans, leaving comparable peer scanning (`O(N^2)`) and linear solves as the primary bottlenecks at higher scale.

## Statistical Caveats

Calibration targets noisy observed trades rather than latent truth, and bonds within a universe share issuer factors and calendar time. Because of cross-bond dependence, selective abstention, and potential regime shifts, unconditional binomial coverage bounds do not apply directly to the market panel; a separate synthetic exchangeable-score test in `EngineTest` checks the finite-sample conformal rank theorem under its exact assumptions.
