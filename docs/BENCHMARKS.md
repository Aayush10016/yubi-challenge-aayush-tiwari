# Measured benchmark evidence

Audit measurements from 4 December 2026, collected before the candidate authorized publication of the revised submission. Raw final audit evidence is in audit-evidence/. The evidence/ directory retains the original frozen submission's measurements and must not be mixed with these results.

All data are synthetic. Seeds 42–46, 180 bonds each, normal and stress. Each entry is an unweighted seed mean ± sample standard deviation, n=5. Price errors are per 100 face; spread errors are basis points. Coverage is raw interval coverage before production abstention, at nominal 90%.

| Scenario | Model | Spread MAE bp | Price MAE | Price coverage | Mean width | Abstention |
|---|---|---|---|---|---|---|
| Normal | last-trade | 10.6150 ± 0.3566 | 0.6306 ± 0.0301 | 0.9311 ± 0.0250 | 3.1443 ± 0.3197 | 0.1711 ± 0.0209 |
| Normal | median | 11.3462 ± 1.3636 | 0.6754 ± 0.0964 | 0.9700 ± 0.0178 | 3.6985 ± 0.6955 | 0.1711 ± 0.0209 |
| Normal | shrinkage | 24.2407 ± 2.2228 | 1.4861 ± 0.2126 | 0.9044 ± 0.0198 | 6.4541 ± 0.9319 | 0.1711 ± 0.0209 |
| Normal | ridge | 6.9447 ± 0.8976 | 0.4144 ± 0.0566 | 0.9867 ± 0.0238 | 2.9753 ± 0.5300 | 0.1711 ± 0.0209 |
| Normal | knn | 17.5655 ± 0.9819 | 1.0332 ± 0.0265 | 0.9511 ± 0.0186 | 4.9634 ± 0.1487 | 0.1711 ± 0.0209 |
| Stress | last-trade | 218.8204 ± 6.3441 | 11.3925 ± 0.6905 | 0.1256 ± 0.0285 | 3.3535 ± 0.3077 | 1.0000 ± 0.0000 |
| Stress | median | 243.7817 ± 8.7274 | 12.7162 ± 0.8652 | 0.0022 ± 0.0030 | 3.7376 ± 0.2271 | 1.0000 ± 0.0000 |
| Stress | shrinkage | 179.7938 ± 6.1617 | 8.9631 ± 0.6196 | 0.0011 ± 0.0025 | 5.8009 ± 0.4500 | 1.0000 ± 0.0000 |
| Stress | ridge | 172.3560 ± 4.5954 | 8.5948 ± 0.5299 | 0.0000 ± 0.0000 | 2.5522 ± 0.1899 | 1.0000 ± 0.0000 |
| Stress | knn | 176.3771 ± 4.4873 | 8.7480 ± 0.5189 | 0.0022 ± 0.0030 | 4.4169 ± 0.5756 | 1.0000 ± 0.0000 |

Separate chronological validation selects ridge. The revised prequential monitor scores each trade strictly before its event, using a historical curve. Normal ridge abstention is 17.11%; no normal ridge seed entirely abstains. Stress ridge raw coverage remains zero and production abstains for all five stress seeds. Accepted coverage is undefined when nothing is accepted; JSON uses null. Other models' failures remain visible. The monitor's prespecified likelihood threshold accounts for observation count; its conditional-null interpretation is not guaranteed for this dependent panel.

## Environment and cold execution

Intel Core i5-11300H, eight host logical processors, Windows 11 / Docker Desktop WSL2; approximately 3.7 GiB container memory. Temurin 17.0.17+10 Linux amd64, four active processors; build heap 256 MiB and runtime heap 384 MiB, SerialGC. Final cold make run: 33 seconds (21 build + 12 runtime, integer-second Make timing); application pipeline 9.791193962 seconds. Base image pre-pulled; no layer cache; build and runtime network disabled. This is an uncommitted source worktree, not a new public commit or clean Git clone. The source fingerprint is recorded in audit-evidence/provenance.json.

The unchanged versioned 55,248,022-byte build archive is verified before offline resolution. OCI digest was reverified against the registry. Original frozen baseline cold-clone evidence and JRE/JDK comparison remain in evidence/; no new runtime-image comparison was performed. Host contention explains variability; these single runs are not latency guarantees.

## Latency and throughput

Single valuation microseconds: {"p50":18.368,"p95":28.093,"p99":46.137}. Ten-thousand-request batch milliseconds: {"p50":82.796824,"p95":97.436461,"p99":97.436461}. Seven batch repeats have limited tail resolution; p95/p99 can coincide. The batch repeats the 180-bond universe. Warmup/iterations and environment are retained in benchmarks.json.

Cached-flow throughput: double 6051941 prices/s; DECIMAL128 9142 prices/s. This custom harness is a diagnostic, not a production capacity claim.

## Matched 1x/10x measurement

| Bonds | Facts | Generation s | Features + fit s | Batch s | Accepted |
|---|---|---|---|---|---|
| 180 | 1651 | 0.1105 | 0.5074 | 0.0271 | 146 |
| 1800 | 15957 | 0.0740 | 2.4391 | 0.0987 | 1705 |

Seed 42 normal, sequential 1x then 10x; one matched run, not a confidence interval. Snapshot indexes and cached candidate vectors remove repeated ledger scans and allocations. Comparable candidate scanning and fitting remain the scaling bottlenecks; add rating-sector/maturity range indexes and issuer aggregates next. Drift evidence is retained in scaling.json: 3/57 nominal misses at 1x and 66/594 at 10x; neither triggers the corrected alert.

## Statistical limits

Noisy observed-label calibration and latent-truth scoring are different targets. Correlated bonds, chronological sampling, selection by abstention and market shift prevent unconditional binomial guarantees. The independent exchangeable-score test checks the rank theorem under its own assumptions. Price-coverage and spread-coverage events are equal under exact repricing for a fixed curve; this does not cover arbitrary benchmark estimation error. Adaptive alpha is diagnostic and does not restore arbitrary-shift coverage. Raw JSON includes 80/90/95% levels, all models, bucket coverage, Winkler/pinball scores and ECE.

## Larger terminating command

Final make run-full completed all ten 1,800-bond experiments, five normal and five stress seeds, in 78 seconds total with cached Docker layers; application pipeline 64.475066554 seconds. This is not a second cold-build measurement. Raw results, phase timings and log are in audit-evidence/full-*.
