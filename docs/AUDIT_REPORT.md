# Submission audit — 4 December 2026

## Publication status

The candidate explicitly authorized reopening the earlier freeze and publishing these audited improvements on 4 December 2026. The prior frozen baseline was 088e8c24e17ae70a52bede28ea7f62780f48018f. Audit measurements were collected before publication; provenance.json records those source bytes rather than a commit identifier. The new authoritative SHA is verified and recorded externally at handoff. Never publish after the new freeze or 6 December 2026, 17:00 IST.

## Findings resolved

1. Enforced visible peer rating migrations, label knowledge time, historical curve availability and pre-event drift prediction.
2. Validated directly constructed snapshots and revision identity. Replaced ambiguous record rendering with explicit canonical fields; retained valuation time and policy in certificate outputs.
3. Corrected rating-sector key collision; rejected nonfinite/overflowing numerical systems and invalid curve/rating facts; bounded pathological schedule sizes.
4. Added reusable snapshot indexes and cached kNN vectors with deterministic tie handling.
5. Replaced the sample-size-blind production drift threshold with a prespecified likelihood CUSUM. Nominal scores drive the alert; adaptive-alpha scores remain diagnostic. A larger normal sample now retains supported valuations instead of triggering a fixed-threshold false alarm.
6. Shared the safe mount/directory/UID recipe between run and run-full; rejected ignored/duplicate CLI flags and forwarded service input/as-of settings.
7. Added automated live HTTP coverage for health, valuations, what-if, certificate retrieval, ABSTAIN nulls, policy failures and missing IDs; added service truth-isolation enforcement.
8. Updated benchmark provenance, submission, defense notes and AI audit with actual final measurements.

## Verification evidence

- 38 tests passed, zero failures/errors/skips; full service-profile Maven package took 47.994 seconds. Includes 10,000 randomized double/decimal cases, daily-enumerated R1/R2 references, day-count accrual bounds, future-data/label/curve isolation, canonical collisions, replay, deterministic two-demo output, interval nesting/propagation, state swaps and HTTP tests.
- Final no-layer-cache, network-disabled make run: 33 seconds (21 build + 12 runtime); app pipeline 9.791193962 seconds. Pre-pulled pinned base, same offline archive as frozen submission.
- Actual make run-full: 78 seconds, cached image layers, app pipeline 64.475066554 seconds; all ten experiments completed.
- Five seeds 42–46, normal and stress, 180 bonds: 150 metric rows. At nominal 90%, normal ridge spread MAE 6.9447 bp, price MAE 0.41435, raw price coverage 98.6667%, abstention 17.1111%. Stress raw coverage zero; all stress valuations abstain.
- Matched 180/1,800-bond normal feature/fit: 0.5074/2.4391 seconds; 146/1,705 accepted. One matched measurement, not a confidence interval.
- Single p95 28.093 microseconds; repeated-universe 10,000-request batch p95 97.436461 milliseconds. Seven batch repeats limit tail resolution.
- Exact OCI index digest reverified against registry. Build cache SHA256 checked by actual cold build; wrapper pins Maven 3.9.9 and distribution checksum.
- SUBMISSION.md: 662 whitespace-delimited words, exact eight required sections; the final JUnit structure/word-count check passed.
- Final service-profile formatting check passed (2.269 seconds); final submission-check build passed (3.793 seconds).

Final logs and machine-readable measurements are under audit-evidence/. The older evidence/ directory is retained as the original frozen baseline. Source fingerprint identifies the uncommitted audited source; it is explicitly not a Git SHA. No claim of a fresh-clone check for an unpublished commit is made. The original frozen commit's clean-clone evidence remains available.

## Requirement cross-check

| Requirement | Result / boundary |
|---|---|
| Problem 2 inference with uncertainty | Implemented; mathematical claims restricted to stated assumptions |
| Java 17 multi-module layout; external tests | core, engine, simulation, eval, cli; optional service; all tests under tests/module |
| One command, terminating under three minutes | Actual cold run 33 seconds on stated host; no absolute timing guarantee on unknown hardware |
| Exact pinning and reproducible container | Exact OCI tag/digest, wrapper/distribution checksum, pinned Maven versions, checksum-verified offline archive |
| Pure default runtime; thin optional Spring | Zero external batch runtime dependencies; service profile separate |
| Bond math and independent references | Six day counts, short first stubs/EOM, business adjustment schedule API, double/decimal checks; valuation uses unadjusted dates |
| Leakage and hidden-truth isolation | Snapshot clocks/integrity, label provenance, curve provenance, chronological partitions, Maven/ArchUnit boundaries |
| Required models | Hierarchical pooling, ridge, kNN plus last-trade/median baselines; no optional GBT/blend |
| Conformal and exact price propagation | Normalized Mondrian finite-sample ranks, pooled diagnostic fallback, small-group abstention; no arbitrary-shift guarantee |
| Drift and adaptive correction | Bounded prequential alert window and separate clipped adaptive-alpha diagnostic; no persistent online observation service or automatic retraining |
| Certificate / concurrency | Canonical SHA256 integrity and replay; immutable atomic snapshots; deterministic batches |
| Reviewer data, report, service | Validated CSV path; terminating SVG/JSON report; automated HTTP tests; visual UI inspection was not available |
| Benchmarks and scaling | Five seeds, three alpha levels, all models, raw/accepted/conditional coverage and scaling retained; dependent-panel binomial guarantee deliberately not claimed |
| Documentation and defense | README, SUBMISSION, benchmark tables, convention/assumption limits, defense drills and honest AI defect log |
| Exact target SHA inside its own commit | Disclosed literal-header exception; authoritative SHA must be external; do not substitute an ancestor |
| Coordinator / Google Form | Not submitted; form URL and assigned coordinator details were not supplied |

## Remaining limits

Synthetic truth is a controlled proxy, not market evidence. Confidence is an evidence/width score, not a correctness probability. The likelihood alert's 1% interpretation requires a conditional miss-probability null; dependent split-conformal panel scores need not satisfy it. Some baseline models can still alert in normal scenarios; raw and accepted metrics retain that cost. Curves are matched-maturity yield benchmarks rather than arbitrage-free zero-curve/OAS models. Callable/floating/defaulted instruments, long stubs, market ex-coupon rules and adjusted-date valuation are unsupported. Public API documentation is focused on conventions and class boundaries rather than exhaustive per-accessor Javadoc. A real institution's full legal name has not been inferred from VIT.

No implementation can be certified perfect or guarantee selection. This audit closes the concrete defects discovered and preserves the limitations needed for an honest defense.
