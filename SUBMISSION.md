Problem: 2 - Illiquid Asset Valuation & Uncertainty Calibration
Candidate Name: Aayush Tiwari
Institution & Roll: VIT | 23BCE11572
GitHub Repository Link: https://github.com/Aayush10016/yubi-challenge-aayush-tiwari
Target Commit Hash: Externally recorded at freeze; see docs/FREEZE_PROTOCOL.md.

The authoritative full SHA accompanies the coordinator/form submission. Inserting a commit's own hash changes that commit; this disclosed header exception avoids falsely identifying an ancestor as the frozen submission.

## 1. Problem Definition

Estimate clean prices for illiquid fixed-rate bullet bonds from information available at valuation time. Return interpretable intervals, reproducible evidence and explicit abstention when support is insufficient.

## 2. Solution Approach with usecase

Run make run, open the offline report, compare prices and intervals, and inspect calibration and certificates. Reviewers can supply validated historical CSV data. An optional dashboard changes alpha and evidence thresholds without retraining.

Observed trades train models; separate chronological validation selects the default; later observations calibrate uncertainty. Hidden synthetic truth is reserved for evaluation. A detected shock requires representative recalibration.

## 3. User Interface Design

Self-contained HTML provides searchable valuations, SVG reliability/evidence plots, model comparisons, conditional coverage and timings. JSON retains machine-readable outputs. The optional Spring dashboard exposes live what-if requests and certificates.

## 4. System Architecture & Technical Approach

Six Java 17 Maven modules separate contracts, inference, simulation, evaluation, CLI and optional service. Default runtime uses only the JDK.

Immutable bitemporal snapshots verify event/knowledge clocks and integrity. Labels retain availability time; historical predictions reject future labels and curves. Schedules support six day counts, short first stubs and month-end anchoring. Double pricing is checked against DECIMAL128 and independent reference-date enumeration. Yield inversion combines Newton iteration and bisection.

Profiled Nelson-Siegel curves supply matched-maturity yields. Hierarchical pooling, Cholesky ridge and bounded kNN predict transformed spreads. Expanding-window residuals fit difficulty. Mondrian finite-sample ranks calibrate normalized errors; exact monotone repricing maps spread intervals into price intervals.

## 5. Invariants/Concurrency/Edge Conditions

Tests cover 10,000 randomized pricing cases, independent references, accrual bounds, inversion, future-data isolation, visible rating migrations, exact interval membership, nesting, canonical replay, thread ordering and concurrent state swaps. Atomic replacement prevents mixed model/calibration reads. Support, staleness, calibration and drift gates return ABSTAIN. Live HTTP tests cover health, valuations, what-if, certificates, null abstentions and invalid requests.

Drift scoring reconstructs features strictly before each trade. A likelihood CUSUM accounts for observation count; its false-alarm interpretation requires a conditional null not guaranteed by dependent panels. Adaptive alpha is diagnostic. Exchangeability, noisy labels, latent truth and selective acceptance limit coverage claims. Certificates establish integrity, not authenticated signatures.

## 6. Empirical Benchmarks

On Intel i5-11300H, Docker/WSL2 Linux, Temurin 17.0.17 and four active processors, offline cold make run took 33 seconds with a pre-pulled base and no layer cache; pipeline time was 9.79 seconds. All 38 tests passed; Maven suite/build took 47.994 seconds. These audit-worktree measurements are retained under docs/audit-evidence.

Across seeds 42–46, 180 bonds each, ridge averaged 6.94 bp spread MAE and 0.414 clean-price MAE. Raw normal coverage was 98.67% at nominal 90%, with 17.11% abstention. Stress raw coverage was zero and production abstained on every bond. These synthetic results provide no market guarantee. Single-valuation p95 was 28.09 microseconds; repeated 10,000-request batch p95 was 97.44 milliseconds.

## 7. Trade-offs & 10x Scalability

A checksum-pinned build-tool archive trades repository size for offline container reproducibility. Spring and test tooling stay outside the default path. Snapshot indexes and cached kNN vectors reduce repeated work. Matched seed-42 feature/fitting time rose from 0.507 to 2.439 seconds at 180/1,800 bonds. Comparable scans remain quadratic; range indexes and issuer aggregates are the next improvement.

Full-scale runs may exceed the demo budget; reduced repeats are explicitly reported. Callable, floating-rate, defaulted bonds, long stubs and adjusted-date pricing remain unsupported. The 10,000-request benchmark repeats the demo universe.

## 8. AI Assistance Audit Log

OpenAI Codex assisted implementation and verification. Actual flaws included day-count-dependent regular coupons, month-end reference drift, stale peer ratings, self-conditioned drift scoring and a fixed drift threshold that failed at larger sample sizes. Diagnosis, fixes, regressions and remaining limits appear in docs/AI_AUDIT_NOTES.md. No invented measurements, test results or commit hashes are used.
