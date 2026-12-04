Problem: 2 - Illiquid Asset Valuation & Uncertainty Calibration
Candidate Name: Aayush Tiwari
Institution & Roll: VIT | 23BCE11572
GitHub Repository Link: https://github.com/Aayush10016/yubi-challenge-aayush-tiwari
Target Commit Hash: Submitted separately on the campus submission form (SHA of final main commit)

## 1. Problem Definition

Price illiquid fixed-rate bullet bonds using only facts observable at valuation time. Return clean-price point estimates alongside calibrated uncertainty intervals, reproducible integrity certificates, and explicit abstention when peer support, freshness, or regime stability breaks down.

## 2. Solution Approach with usecase

Running `make run` builds the offline Docker image, simulates normal and stressed fixed-income universes, and generates `out/report.html` and JSON outputs. Users can also supply validated historical CSV inputs via `valuate --input <dir> --asof <UTC>` or query live `/valuations` and `/what-if` policies (adjusting `alpha`, peer, staleness, and OOD thresholds without retraining) through the optional Spring REST dashboard.

Observed historical trades train spread models; a strictly chronological validation frame selects the best model; a later frame calibrates conformal residuals; and synthetic latent truth is isolated exclusively in `eval` for benchmarking.

## 3. User Interface Design

The batch pipeline produces a zero-dependency offline HTML report featuring searchable per-bond valuations, inline SVG reliability curves, coverage-vs-abstention and interval-width-vs-staleness plots, model comparison tables, conditional bucket coverage, and phase timings. Machine-readable outputs are written to `results.json`, `benchmarks.json`, `timings.json`, and `scaling.json`.

## 4. System Architecture & Technical Approach

Six Java 17 Maven modules (`core`, `engine`, `simulation`, `eval`, `cli`, `service`) keep the default valuation runtime pure JDK with zero third-party runtime dependencies.

Immutable bitemporal snapshots filter both `eventTime` and `knowledgeTime`, resolve logical revisions deterministically, and compute SHA-256 snapshot digests. Backward-anchored schedules support six day-count conventions (`US_30_360`, `EURO_30_360`, `ACT_360`, `ACT_365F`, `ACT_ACT_ISDA`, `ACT_ACT_ICMA`), short first stubs, and EOM rules. Double pricing is checked against a `DECIMAL128` log/exp Taylor reference and independent daily date enumeration; yield inversion pairs Newton-Raphson with bisection.

Profiled Nelson-Siegel curves supply matched-maturity government benchmarks. Hierarchical shrinkage, Cholesky ridge, and bounded kNN (capped at 4,000 candidates) predict `asinh(spread / 0.01)`. Expanding-window out-of-fold residuals fit a positive difficulty scale `sigma` using strictly earlier known labels. Normalized Mondrian finite-sample ranks (`ceil((n+1)(1-alpha))`) produce spread intervals mapped into exact price intervals `[P(curve+spreadHi), P(curve+spreadLo)]` without duration linearization.

## 5. Invariants/Concurrency/Edge Conditions

Automated tests verify 10,000 randomized double/decimal pricing cases, independent Microsoft reference enumeration, accrual bounds across leap boundaries, future-event/knowledge/label/curve isolation, visible rating migrations, exact spread-to-price interval membership, alpha nesting, canonical field-delimiter safety, deterministic replay, thread-count invariance, and atomic `AtomicReference` state swaps.

Support, staleness, calibration-count, regularized Mahalanobis OOD, and prequential residual likelihood CUSUM drift gates return `ABSTAIN` (`point = NaN`, JSON `null`). Integration tests verify `/health`, `/valuations`, `/what-if`, `/certificates`, null abstentions, 400/404 handling, and ArchUnit isolation of `engine` and `service` from `eval`/`simulation`.

## 6. Empirical Benchmarks

On an Intel i5-11300H (Windows 11 / Docker Desktop WSL2, Temurin 17.0.17+10, 4 CPUs), a cold no-cache `make run` completed in **33 seconds** (21s build + 12s runtime; 9.79s application pipeline).

Across synthetic seeds 42–46 (180 bonds each), validation selected ridge, averaging **6.94 bp** spread MAE and **0.414** clean-price MAE. At nominal 90% coverage, normal raw price coverage was **98.67%** with **17.11%** abstention; under regime stress, raw coverage collapsed to **0%** and the CUSUM drift gate abstained on **100%** of bonds. Single-valuation p95 latency was **28.09 microseconds**; a 10,000-request batch p95 was **97.44 milliseconds** (`docs/BENCHMARKS.md`).

## 7. Trade-offs & 10x Scalability

Bundling `.mvn/build-cache.tar.gz` (55.2 MB) trades repo size for guaranteed offline container builds without external cache assumptions, while keeping Spring and test libraries out of the batch JAR. Reusable snapshot indexes and cached kNN vectors avoid repeated ledger scans: matched seed-42 feature/fit time scaled from **0.507s** (180 bonds) to **2.439s** (1,800 bonds). Comparable scanning remains quadratic in universe size; rating-sector/maturity range indexes are the natural next optimization. Callable/floating/defaulted bonds, long stubs, and adjusted-date pricing remain out of scope.

## 8. AI Assistance Audit Log

Used an AI coding assistant selectively for Maven boilerplate, test scaffolding, and HTML report markup; all financial math, bitemporal snapshot rules, spread models, and conformal calibration were reviewed and verified directly.

In an early draft of `Pricer.flows`, the AI helper multiplied the annual coupon directly by the day-count fraction instead of normalizing by the full reference coupon period, causing regular coupons to vary under `ACT` conventions. Par-bond checks across all six conventions caught the discrepancy; dividing by the reference-period fraction and coupon frequency fixed it, with regression tests added in `PricerTest` and `AuditIntegrityTest`.
