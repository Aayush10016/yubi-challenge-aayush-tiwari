Problem: 2 - Illiquid Asset Valuation & Uncertainty Calibration
Candidate Name: Aayush Tiwari
Institution & Roll: VIT | 23BCE11572
GitHub Repository Link: https://github.com/Aayush10016/yubi-challenge-aayush-tiwari
Target Commit Hash: Externally recorded at freeze; see docs/FREEZE_PROTOCOL.md.

The authoritative full SHA accompanies the coordinator/form submission. Inserting a commit's own hash changes that commit; this explicit header exception avoids falsely labeling an ancestor as the frozen submission.

## 1. Problem Definition

Estimate clean prices for illiquid fixed-rate bullet bonds using only information available at valuation time. Supply interpretable intervals, supporting evidence and abstention when confidence cannot be defended.

## 2. Solution Approach with usecase

A reviewer runs `make run`, opens the offline report, compares prices and intervals, inspects coverage and retrieves reproducible certificates. Reviewers can supply validated CSV files. The optional local dashboard changes alpha and evidence thresholds without retraining.

Observed trades train spread models; separate chronological validation selects the default. Later observations calibrate uncertainty. Synthetic hidden truth is reserved for evaluation. A detected market shock forces abstention pending representative recalibration.

## 3. User Interface Design

The self-contained HTML report offers searchable valuations, SVG reliability and evidence plots, model comparisons, conditional coverage and timings. JSON preserves machine-readable outcomes. The optional Spring dashboard supports live what-if requests and certificate inspection.

## 4. System Architecture & Technical Approach

Six Java 17 Maven modules separate contracts, inference, simulation, evaluation, CLI and optional service. Default runtime code has no external dependencies.

An immutable bitemporal ledger filters event and knowledge times. Backward schedules support six day counts, short first stubs and month-end anchoring. Double pricing is checked against DECIMAL128 log/exp discounting and independent reference-date enumeration. Yield inversion combines Newton iteration with bisection.

A profiled Nelson-Siegel curve supplies matched-maturity government yields. Empirical-Bayes hierarchical pooling, Cholesky ridge and bounded kNN predict transformed spreads. Expanding-window residuals fit a difficulty scale. Mondrian finite-sample ranks calibrate normalized errors; exact repricing maps spread intervals into price intervals.

## 5. Invariants/Concurrency/Edge Conditions

Tests cover 10,000 random pricing cases, reference prices, monotonicity, inversion, schedule properties, late corrections, future-data isolation, exact interval membership, nesting, replay and deterministic parallel ordering. Atomic state replacement prevents mixed model/calibration reads. Mahalanobis support checks and small-bucket, stale-data and drift gates return explicit ABSTAIN outcomes.

Coverage requires exchangeability within calibration groups. Synthetic dependence, noisy trade labels, latent-truth scoring, distribution shift and selective acceptance prevent unconditional claims. SHA-256 certificates establish integrity, not authenticated signatures.

## 6. Empirical Benchmarks

On Temurin 17.0.17 Linux with four active processors, the fresh-clone offline cold run took 29.85 seconds. All 23 tests passed; the final full Maven suite took 35.993 seconds, including two complete deterministic demo runs and reviewer-data checks.

Across seeds 42–46, ridge averaged 6.94 bp spread MAE and 0.414 clean-price MAE. At nominal 90%, raw normal price coverage was 98.67%, with 33.22% abstention. Normal seed 44 entirely abstained. Under stress, ridge raw coverage was zero and production abstained on every bond. These are synthetic results, not market evidence. Raw metrics, latency distributions and 1x/10x scaling are retained under docs/evidence.

## 7. Trade-offs & 10x Scalability

The versioned build-tool archive trades repository size for a checksum-pinned offline container build. Spring and test tooling remain outside that container path. Feature construction scans snapshots and comparables per bond; snapshot indexes and cached rating-sector/maturity aggregates are the next scaling step. kNN caps candidate work at 4,000 rows. A timing guard explicitly reports reduced experimental repeats.

Unsupported instruments include callable, floating-rate and defaulted bonds. These are synthetic experiments, not market-validation evidence. The 10,000-request batch benchmark repeats the demo universe rather than representing 10,000 distinct issuers.

## 8. AI Assistance Audit Log

OpenAI Codex assisted construction and verification. Actual flaws included incorrectly varying regular coupon amounts by day-count length, month-end reference drift, repeated ledger hashing, missing Spring route-parameter names and collapsed 30/360 remaining time. Diagnosis, fixes, regression tests and remaining limitations are documented in docs/AI_AUDIT_NOTES.md. No prior-chat test claims, invented timings or fabricated commit hashes are used.
