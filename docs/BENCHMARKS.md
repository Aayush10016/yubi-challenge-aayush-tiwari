# Measured benchmark evidence

All results are synthetic. Normal and stress experiments use seeds 42–46 with 180 bonds per scenario. Values below are unweighted seed means ± sample standard deviation, n=5. Price errors are per 100 face; spread errors are basis points. Coverage is raw interval coverage before production abstention.

| Scenario | Model | Spread MAE bp | Price MAE | Price coverage | Mean width | Abstention |
|---|---|---|---|---|---|---|
| Normal | last-trade | 10.6150 ± 0.3566 | 0.6306 ± 0.0301 | 0.9311 ± 0.0250 | 3.1443 ± 0.3197 | 0.1711 ± 0.0209 |
| Normal | median | 11.3462 ± 1.3636 | 0.6754 ± 0.0964 | 0.9700 ± 0.0178 | 3.6985 ± 0.6955 | 0.1711 ± 0.0209 |
| Normal | shrinkage | 24.2407 ± 2.2228 | 1.4861 ± 0.2126 | 0.9044 ± 0.0198 | 6.4541 ± 0.9319 | 0.1711 ± 0.0209 |
| Normal | ridge | 6.9447 ± 0.8976 | 0.4144 ± 0.0566 | 0.9867 ± 0.0238 | 2.9753 ± 0.5300 | 0.3322 ± 0.3737 |
| Normal | knn | 17.5655 ± 0.9819 | 1.0332 ± 0.0265 | 0.9511 ± 0.0186 | 4.9634 ± 0.1487 | 0.1711 ± 0.0209 |
| Stress | last-trade | 218.5308 ± 6.0086 | 11.3778 ± 0.6773 | 0.1267 ± 0.0287 | 3.3510 ± 0.3195 | 0.2478 ± 0.0262 |
| Stress | median | 241.4539 ± 7.3530 | 12.5492 ± 0.7945 | 0.0000 ± 0.0000 | 3.9094 ± 0.3064 | 1.0000 ± 0.0000 |
| Stress | shrinkage | 179.7938 ± 6.1617 | 8.9631 ± 0.6196 | 0.0011 ± 0.0025 | 5.8606 ± 0.4433 | 1.0000 ± 0.0000 |
| Stress | ridge | 172.3376 ± 4.5869 | 8.5935 ± 0.5296 | 0.0000 ± 0.0000 | 2.5637 ± 0.1922 | 1.0000 ± 0.0000 |
| Stress | knn | 176.3764 ± 4.4851 | 8.7479 ± 0.5187 | 0.0022 ± 0.0050 | 4.5854 ± 0.6544 | 1.0000 ± 0.0000 |

The validation-selected default is ridge. Normal seed 44 entirely abstained after the observable drift diagnostic fired, so conservative gating has a material cost even in the normal scenario. Stress raw price coverage is zero for ridge, and production abstains for all five stress seeds. Accepted coverage is undefined when no predictions are accepted; JSON uses null. These failures and costs are not hidden.

## Runtime and provenance

Fresh-clone offline cold make run: 29.85 seconds wall time. Base image was pre-pulled; build layers were not cached; build and runtime networking were disabled. Tested source commit: `1661c254a2fbcd681cb9ae16d1ac61c9e98bdf83`. The final documentation-only commit is identified externally at freeze.

CPU: Intel Core i5-11300H, eight host logical processors; JVM active processors: four. Docker Desktop/WSL2 Linux, approximately 3.7 GiB container memory. JDK 17.0.17+10. Build heap 256 MiB; batch heap 384 MiB; Serial GC. Earlier 131-second and 223-second runs under the former settings are retained in this folder. A 55,248,022-byte checksum-pinned vendored build-tool archive removes network resolution from the build.

Single valuation latency, microseconds: {"p50":24.496,"p95":76.174,"p99":284.916}. Batch of 10,000 requests, milliseconds: {"p50":103.051318,"p95":165.168595,"p99":165.168595}. Seven batch repeats have limited tail resolution; p95/p99 can coincide. The batch repeats the 180-bond universe.

Precomputed-flow throughput: double 3872044 prices/s; DECIMAL128 3590 prices/s. See benchmarks.json for warmup, iteration and environment details; this custom harness is not a substitute for a full production capacity study.

## Scaling

Matched seed 42, same final algorithm, sequential 1x/10x measurements:

| Bonds | Facts | Generation s | Features + fit s | Batch s | Accepted |
|---|---|---|---|---|---|
| 180 | 1651 | 0.0636 | 0.5101 | 0.0465 | 146 |
| 1800 | 15957 | 0.0589 | 15.6562 | 0.0869 | 1705 |

This is one matched run, not a confidence interval; 1x precedes 10x and benefits differently from JIT. Feature scans, candidate-vector construction and fitting dominate, rather than the final batch. Cache immutable candidate vectors and build per-snapshot bond/issuer/rating-sector/maturity indexes as the next remediation.

## Limits

Observed noisy labels and latent truth are different targets. Evaluation now expresses oracle spread relative to the fitted benchmark, and every reported price-coverage value equals its corresponding spread-coverage value. Binomial guarantees do not follow for a dependent, shifted synthetic panel. Alpha adaptation and CUSUM are diagnostics, not arbitrary-drift guarantees. Raw JSON retains all models, alpha levels, errors, Winkler/pinball scores, ECE and bucket coverage.

Runtime comparison used pre-pulled images: separate-JRE build/run 47.40 seconds wall (45 rounded by Make), JDK reuse 23.14 seconds. These are single trials with host variability; fresh network pull cost was excluded. JDK reuse was selected and avoids downloading a second base image.
