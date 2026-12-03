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
