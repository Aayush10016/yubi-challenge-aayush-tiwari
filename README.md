# Yubi Challenge · Illiquid bond valuation

**Aayush Tiwari · VIT · 23BCE11572 · Problem 2**

Java 17 inference for fixed-rate bullet bonds: point-in-time observations, calibrated spread intervals, exact endpoint repricing, and explicit abstention. Synthetic experiments are controlled validation, not real-market proof.

## Run

Prerequisites: Docker with Linux containers, GNU Make and a POSIX shell. On Windows use Git Bash with Make on PATH. No host Java or Maven is needed:

```sh
make run
```

This builds, runs five normal and five stressed experiments, writes `out/report.html`, canonical `out/results.json`, `out/benchmarks.json`, `out/timings.json` and `out/make-timings.json`, then exits. The HTML has no CDN or server requirement. Runtime networking is disabled. The image defaults to a non-root user; Make maps host UID/GID for writable Linux bind mounts.

**Audited offline cold build plus demo: 33 seconds**, with a pre-pulled base and no Docker layer cache (21 build + 12 runtime; application pipeline 9.79 seconds). Actual audit worktree logs are retained under `docs/audit-evidence`; the original frozen clean-clone checks remain under `docs/evidence`. See `docs/AUDIT_REPORT.md` for publication status. Host: Intel i5-11300H, 8 logical processors, Windows 11, Docker Desktop/WSL2, approximately 3.7 GiB container memory. Container: Temurin 17.0.17+10. Host load affects timings.

An initial online build exceeded the limit: dependency preparation took 289.7 seconds; a smaller online build still took 215.79 seconds overall. The final build verifies and unpacks a **55,248,022-byte versioned build-tool archive**, resolves offline, then compiles offline. This source-controlled bundle is not an assumed warm Docker layer or host cache. Its size is an explicit reproducibility trade-off. `docs/BUILD_TOOL_INVENTORY.md` lists artifacts; POMs and embedded notices are preserved. No third-party runtime library enters the batch JAR. Spring and test libraries stay outside the container path.

The measured faster default reuses the JDK image for runtime; a separate JRE comparison is retained in the evidence. Images are pinned by exact tag and verified OCI index digest. Maven Wrapper 3.3.2 pins Maven 3.9.9 and its distribution SHA-256. Java 17 is enforced. The Windows wrapper has a documented quoted-path fix.

## Architecture and data flow

```text
CSV / seeded simulation
       |
append-only ledger -- asOf(event AND knowledge time)
       |
immutable snapshot -> government curve -> observable features
       |                                      |
contractual cash flows                  shrinkage / ridge / kNN
       |                                      |
monotone pricer       <- normalized Mondrian conformal interval
       |                                      |
price + interval + certificate <- support / OOD / drift gates
       |
CLI -> offline HTML + JSON       optional Spring adapter

hidden synthetic truth --------------------> eval only
```

| Module | Responsibility | Runtime dependencies |
|---|---|---|
| core | Contracts, schedules, day counts, pricing/risk, ledger | JDK |
| engine | CSV, curve, features, models, uncertainty, atomic valuation | core |
| simulation | Seeded observable synthetic market | core |
| eval | Hidden truth, experiments, benchmarks, report | engine, simulation |
| cli | Batch commands and terminating demo | eval |
| service | Optional REST/dashboard | engine, Spring Boot 3.4.1 |

Modules live under `src/`; all tests are under `tests/<module>`. Engine and service cannot depend on eval/simulation. ArchUnit checks engine imports. The container JAR uses the JDK jar tool; normal local packaging uses pinned Shade.

## Conventions and guarantees

Prices are per 100 face; rates are decimals. Annual/semiannual/quarterly schedules anchor backward from maturity. Regular coupons are coupon/frequency; short first stubs prorate against a full reference period. Six day counts, EOM, holiday predicates, Following and Modified Following are implemented. Valuation currently uses unadjusted contractual dates; long stubs, market ex-coupon rules and adjusted-date pricing are unsupported.

Negative yields are supported above minus coupon frequency. Settlement on a coupon date is ex that coupon; at/after maturity is rejected. If 30/360 collapses positive remaining calendar time to zero, actual/reference days and matching accrued complement preserve positive discount time. This explicit exception is not universal Excel equivalence.

The double pricer is checked against DECIMAL128 log/exp discounting on 10,000 seeded bonds. High precision is rounded and shares schedules; an independent day-by-day coupon-date enumeration also checks the reference example. R1 has 20 payments, accrued 1.4375 and clean price 94.63436162 within 5e-9. Sources: [Microsoft PRICE](https://support.microsoft.com/en-us/excel/functions/price-function), [Microsoft YIELD](https://support.microsoft.com/en-us/excel/functions/yield-function). The high-precision reference figures are independently calculated; Microsoft supplies the parameters and rounded illustrations.

Nelson-Siegel fitting profiles bounded tau values and solves linear betas, replacing a general nonlinear optimizer. Spread is matched-maturity yield spread, not Z-spread/OAS. Models use asinh(spread/0.01), with moment-estimated hierarchical pooling, Cholesky ridge and subject-excluding kNN capped at 4,000 candidates. Separate chronological validation selects the model; test truth never does.

Expanding-window residuals fit a positive difficulty scale, using only earlier feature frames whose labels were already known. Data-fitted curves retain their snapshot time; future models or curves cannot value earlier rows. Manually supplied curves are explicitly timeless assumptions. Normalized scores use the finite-sample rank ceil((n+1)(1-alpha)); an out-of-range rank gives infinity. Small buckets use pooled diagnostic ranks but production abstains below the group minimum. Endpoints map to [P(curve+spreadHi), P(curve+spreadLo)] without linearization. Benchmark curve error is not automatically covered.

The confidence score combines support saturation and relative width, clipped to [0,1]; it is not a correctness probability. A regularized full Mahalanobis gate uses a training-quantile reference. Recent pre-event residual likelihood CUSUM with a sample-count-aware boundary latches a recalibration requirement. The tested trade and later curves cannot enter its own prediction. Adaptive-alpha bands run separately as diagnostics. The likelihood boundary requires a conditional miss-probability assumption for a false-alarm interpretation; this dependent panel need not satisfy it. Shifted raw coverage failures remain visible; no arbitrary-drift or selective-coverage guarantee is claimed.

## CSV schema and reviewer data

UTF-8, unquoted CSV, exact headers, no blank fields or commas/newlines inside values. Typed validation rejects duplicates, non-finite numbers and invalid contracts with line numbers.

`bonds.csv`: `id,issuer,rating,sector,secured,size,issue,maturity,coupon,frequency,dayCount,eom`

Example: `B1,ISS1,3,INFRA,true,500,2023-01-01,2030-01-01,0.08,2,US_30_360,false`

`trades.csv`, `ratings.csv`, `curve.csv`: `id,revision,bondId,kind,eventTime,knowledgeTime,value,volume`

Times are ISO-8601 UTC instants. TRADE/QUOTE values are yields, RATING values are ordinal integers 1–10, and CURVE uses tenor-in-years as bondId with yield as value. Non-trade volume may be zero. Corrections retain logical IDs and increment revision with actual knowledge time. Arbitrary sectors pool into the non-FINANCE/non-INFRA indicator category.

Seed-42 normal inputs are retained under `out/sample`; other experiments get separate folders. After local packaging, use `java -jar src/cli/target/cli-1.0.0.jar valuate --input <dir> --asof <UTC-instant> --out <dir>`, or pass those arguments to the Docker image with mounted directories. `simulate`, `evaluate` and `report` are also available; report regenerates the evaluation report. `serve` starts the optional service after its profile has been packaged.

Feature frames are asOf minus 150/120/90 days for training, minus 60 for selection and minus 30 for calibration. Observed labels arrive the following day and must be known within seven days. Review data needs these historical labels and at least four government tenors. Insufficient history returns a typed error rather than invented labels. Non-live instruments are explicitly excluded.

## Tests, benchmarks and service

With Java 17 installed, `make test` runs JUnit, jqwik and ArchUnit via the pinned wrapper. `make lint` checks formatting. `make bench` generates five-seed metrics, warmed latency distributions and matched 180/1,800-bond scaling evidence. `make run-full` requests larger experiments; a time guard explicitly reports reduced repeats. Default runtime never downloads Spring or runs tests.

`make serve` separately builds the local Spring service, reading out/sample by default and binding 127.0.0.1:8080. POST `/valuations`, `/what-if` accept id, alpha, nMin, minimumPeers, maxAge, maxOod. GET `/valuations/{id}`, `/certificates/{id}`, `/health` inspect results. Example: `{"id":"B00002","alpha":0.05,"nMin":20}`. Invalid policies return 400; absent stored results return 404; abstained estimates are JSON null. Results are in memory; there is no authentication, persistence or automatic post-shock retraining.

Evidence includes all five models, 80/90/95% nominal levels, price/spread MAE/RMSE, width, Winkler/two-tail pinball scores, conditional and accepted coverage, abstention, reliability plots and per-phase timing. Seven batch repeats give limited tail resolution. The 10,000-request benchmark repeats the demo universe, not 10,000 distinct issuers. Pricing throughput uses cached cash flows; valuation latency includes schedule/certificate work. Timings/environment are separate from deterministic results.json.

## Limits and defense

Reusable snapshot indexes and cached kNN vectors avoid repeated ledger scans and candidate allocation. Comparable scanning and fitting dominate at 10x; rating-sector/maturity range indexes and issuer aggregates are the next optimization. No GBT/stretch blend was added. The simulation includes shared issuer factors, sparse heterogeneous trading, late corrections and an abrupt downgrade/liquidity/curve regime, but remains simplified. Latent truth differs from noisy observed-label calibration; dependent panels do not justify naive binomial coverage guarantees. A separate exchangeable-score test checks the rank theorem under its assumptions.

Snapshots validate their clocks, logical uniqueness and supplied hash. Canonical contracts/facts use explicit length-prefixed fields and stable day-count codes. Certificates are SHA-256 integrity hashes, not authenticated signatures. Retain CSV, valuation time and code revision for replay. Distinct-version atomic swaps and deterministic worker ordering are tested. See `docs/DEFENSE_GUIDE.md`, `docs/AI_AUDIT_NOTES.md`, and `docs/FREEZE_PROTOCOL.md` for limitations and the explicit self-referential SHA-header exception. Submit the externally verified frozen SHA; never push after freeze or **6 December 2026, 17:00 IST**. No coordinator/form submission has been made.
