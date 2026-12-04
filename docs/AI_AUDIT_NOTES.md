# AI assistance audit

Assistant: OpenAI Codex, GPT-6 family as identified by this session. Tools: Java/Maven/Git/Docker/GitHub CLI and connected GitHub tools; temporary Python and Node scripts wrote or inspected files. Browser preview was attempted but blocked by the environment; no visual browser check is claimed. Production valuation, simulation, evaluation and service logic are Java 17. Candidate must independently review and explain every algorithm; no claim is made that they already completed a live defense.

The prior chat reported a partial Linux prototype and test numbers. Its ZIP was unavailable in this Windows workspace, so no prototype code or historical test claims were reused as evidence. Both requirement attachments were recovered from the referenced chat's local attachment paths.

## Actual issues encountered in this work

| Symptom | Diagnosis | Fix and verification |
|---|---|---|
| Generated wrapper pointed to Maven `3`, not `3.9.9` | PowerShell split an unquoted dotted `-D` argument | Regenerated with quoted arguments and checked distributionUrl; builds use exact Maven release. |
| Regular coupon varied with ACT convention period length | Initial implementation multiplied annual coupon directly by the day-count fraction | Normalize by the full reference period, then divide by frequency. Added regular-coupon par tests across every supported convention. |
| Reference period shifted after February truncation | Reference start was calculated from each end date instead of the original maturity anchor | Compute every reference start from maturity and period index; EOM/stub tests cover the boundary. |
| Month-end near-maturity flow rejected as INVALID_FLOWS | US 30/360 maps August 30 to August 31 to zero days | Positive calendar/reference-day fallback for discount time and accrued complement. Near-maturity test covers all conventions. This explicit convention exception is documented. |
| Slow 10k-request certificate benchmark | Full snapshot facts were rendered and hashed for every request | Hash the snapshot identifier, which already commits to the facts; retain bond, feature, policy and output material. Re-run measured benchmarks and replay/thread invariants. |
| Raw stress intervals had almost no coverage | A market jump violates calibration exchangeability | Recent observable residual CUSUM and adaptive-alpha diagnostic force ABSTAIN with DRIFT_RECALIBRATION_REQUIRED. Five seeded stress tests check the gate; raw failures remain visible in reports. |
| Large negative transformed spread could become minus infinity | Direct `log(x + hypot(x,1))` suffers cancellation for negative x | Use signed `log(abs(x)+hypot(x,1))`; normal and stress experiments rerun. |
| Service originally imported evaluation fitting helper | That dependency made hidden-truth code reachable from the service module | Moved historical fitting to pure engine Trainer; removed service's eval dependency. Engine's ArchUnit rule rejects eval/simulation imports. |
| Sample output was overwritten by the final stress seed | All experiments wrote the same sample directory | Preserve first ID seed under out/sample and other scenarios in separate directories, so published example certificates can be replayed from their own inputs. |

| Live certificate GET returned HTTP 400 | Spring could not infer an unnamed route parameter without compiler metadata | Added explicit `@PathVariable("id")` names and repeated GET/POST/what-if checks. |
| Service failed to start after JSON-null serializer was added | Configuration class and bean method generated the same bean name | Gave the customizer a distinct bean name; repeated startup and abstention JSON checks. |
| Offline bundle checksum failed on Windows | SHA-256 manifest used CRLF and Linux treated carriage return as part of the filename | Normalize manifest to LF and enforce it in `.gitattributes`; cold Docker build validates actual archive bytes. |

| Windows wrapper failed when the Maven home contained spaces | Upstream only-script batch launcher expanded its command path without quotes | Quoted the executable path and verified the actual Maven 3.9.9 wrapper in this spaced workspace. |

| Residual folds split rows within a shared observation frame | Row-count blocks were out-of-fold but not strictly forward in time within the same frame | Group folds by snapshot time and fit only on strictly earlier frames; rerun five-seed calibration and stress-gate tests. |
| Model version omitted contract/features and results omitted full policy | Changing static metadata could leave the version identifier unchanged; dynamic replay lacked policy material | Hash full training/calibration contracts and feature vectors, retain policy in results, and rebuild features in Certificate.replay. |
| Price and spread evaluation used different government benchmark definitions | Latent credit spread alone omitted the fitted-curve residual used by the predictor | Express oracle spread relative to the fitted benchmark and independently count exact-repriced price coverage; the equality regression passes. |
| Reviewer report drew zero reliability points without truth | Empty metrics were mapped to numerical zero | Render coverage unavailable and test the actual reviewer CSV path. |
| Extreme numerical prices could underflow to zero or lie outside the yield bracket | IEEE range limits were not explicit | Reject numerical underflow and unbracketed target prices with typed errors; add extreme-value regressions. |

## Limits and reporting discipline

High precision is not mathematical exactness; the decimal reference rounds with DECIMAL128 and shares schedules with the double path. Only the separate example enumeration independently validates that schedule.

Empirical synthetic coverage does not establish real-market reliability. In particular, noisy observed-label calibration and latent-truth scoring are different targets. Cross-bond dependence also makes naive binomial confidence claims inappropriate. No nominal shifted-distribution guarantee is asserted.

SHA-256 integrity certificates are not signed certificates. The self-referential final-commit header cannot honestly contain the exact hash of its own commit; the externally submitted frozen SHA is authoritative. This schema exception is disclosed rather than masked with an unrelated ancestor hash.

Tests, timings and remote verification must be populated from retained actual run outputs. No successful cold build, final SHA, remote push, or coordinator submission is implied by an unexecuted command.

## Post-freeze audit (4 December 2026)

The audit was implemented and measured in a separate worktree while the original main branch stayed frozen. The candidate subsequently explicitly authorized reopening the freeze and publishing this revised submission. Audit results must not be attributed to the original frozen commit.

| Actual finding | Diagnosis and fix | Verification |
|---|---|---|
| Peer rating migrations were ignored in comparable selection | Subject ratings used visible facts while peers used static issue ratings. Reusable snapshot indexes apply visible ratings consistently and exclude non-live peers. | AuditBoundaryTest comparable migration and future-fact regression |
| Drift evidence reused the tested trade as a predictor | Last-trade baselines could fit their own observed label. Reconstruct each prediction strictly before the trade event, with the historical curve and only models whose labels were already available. | Prequential jump fixture also changes later government data without changing earlier diagnostics |
| Fold ordering tracked feature time but omitted label availability | Retain knownAt for every training label and exclude labels unavailable at each residual fold. Reject valuation before the model was available. | Future-label and empty-forward-fold fallback regressions |
| A later fitted curve could enter an earlier valuation | Stamp data-fitted curves with snapshot time; feature construction and valuation reject future curves. Manual curves are explicitly timeless assumptions. | Future-curve regression |
| A fixed drift threshold fired across a larger sample | A threshold of four ignored repeated monitoring opportunities. Production now uses a prespecified likelihood CUSUM (10% null, 30% alternative), log(N/0.01) boundary and minimum ten observations. Adaptive-alpha bands remain a separate diagnostic. | Five seeded stress tests, prequential fixture and measured 1x/10x diagnostics; no threshold tuned to hidden test truth |
| Public snapshot construction could bypass temporal/integrity checks | Verify both clocks, logical uniqueness, canonical ordering and supplied hash; revisions must retain instrument and fact kind. | AuditIntegrityTest |
| Record string rendering was used as canonical contract material | Use explicit length-prefixed fields, numerical hexadecimal encoding, day-count codes, valuation time and algorithm domain tags. Certificate bytes intentionally change. | Adversarial field-boundary fixture and replay tests |
| Rating-sector group names could collide | Rating 1 plus sector 0TECH shared a key with rating 10 plus TECH. Add an explicit boundary separator. | Sector rename invariance fixture |
| Full-run Make path omitted normal mount setup | Share the terminating run recipe, directory setup, UID mapping and Windows path handling; change only scale. | Actual run-full command and retained log |
| CLI accepted ignored or ambiguous options | Validate command-specific flags, reject duplicates and require input for as-of; forward service input/as-of flags. | OptionValidationTest; complete reviewer-data pipeline test |
| Service checks were manual only | Start the actual HTTP server on an ephemeral loopback port using existing dependencies. | API health, valuation/what-if nesting, certificates, ABSTAIN nulls, 400/404 and truth-isolation tests |
| Repeated feature ledger scans and kNN candidate-vector allocations dominated scaling | Cache immutable per-snapshot indexes and model vectors; allocate a neighbor only when it enters the bounded heap. | Measured scaling and deterministic permutation/thread tests |
| Benchmark environment claimed seed 42 even for other inputs | Identify the actual input snapshot instead. | Final benchmark JSON |

The likelihood threshold controls the union over possible change points only under a conditional miss-probability null. Dependent split-conformal panel scores need not satisfy that null. It remains an alert heuristic for this application; no distribution-shift coverage or universal false-alarm guarantee is claimed.
