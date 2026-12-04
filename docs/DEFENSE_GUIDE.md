# Architecture & Technical Defense Notes

Walkthrough order for discussing the system: point-in-time observations -> contractual cash flows -> matched-maturity government yield -> credit-spread prediction -> normalized Mondrian interval -> exact repricing -> evidence/drift gates -> integrity certificate.

## Modeling & Statistical Choices

**Why predict in spread space instead of yield or price space?**
Government benchmark rates drive most of the cross-sectional movement across bonds. Modeling the credit spread residual lets rating, sector, issuer, and staleness features operate on a much smaller, stationary target. The spread here is a matched-maturity yield spread (not Z-spread or OAS); callable and floating-rate instruments are unsupported.

**Why split conformal intervals instead of Bayesian posteriors?**
Split conformal calibration attaches finite-sample distribution-free residual quantiles to any point predictor without specifying a likelihood or prior. It still depends on exchangeability between calibration and evaluation errors.

**What does the finite-sample rank theorem actually guarantee?**
For exchangeable calibration and test scores, taking the order statistic at `ceil((n + 1)(1 - alpha))` guarantees marginal coverage of at least `1 - alpha`. If that rank exceeds `n`, the interval must be infinite rather than clamping to the maximum observed residual. Mondrian grouping strengthens this toward conditional coverage when exchangeability holds within each bucket.

**Why normalize residuals by a difficulty model `sigma`?**
Spread uncertainty varies sharply with credit quality, quote staleness, and peer count. An expanding-window out-of-fold regression fits `log(sigma)` on strictly earlier snapshots whose labels were already known, using a positive floor so scores remain bounded. `sigma` is a learned scaling proxy, not a parametric standard deviation.

**Why Mondrian buckets (`rating x staleness`)?**
High-grade fresh bonds behave differently from low-grade stale bonds. When a bucket falls below `minimumCalibration` (default 20), diagnostics fall back to the pooled score array while the production gate returns `ABSTAIN` (`SMALL_CALIBRATION_BUCKET`).

**What happens under regime shift?**
Abrupt spread widening breaks exchangeability with historical calibration residuals, driving raw coverage toward zero. Rather than silently emitting uncalibrated intervals, the prequential residual monitor latches `DRIFT_RECALIBRATION_REQUIRED` and forces `ABSTAIN` until a new representative state is fitted and swapped in. The accompanying adaptive-alpha tracker is diagnostic only.

**Why not claim raw coverage is guaranteed to equal 90% on market data?**
Observed trade labels carry microstructure noise that latent truth does not, bonds share issuer factors, observations are ordered chronologically, and abstention filters the evaluation set. Marginal, per-bucket, and accepted coverage are reported separately, while `EngineTest.binomialBandOnExchangeableScoresFiveSeeds` isolates and checks the rank theorem under i.i.d. exchangeable draws.

**Why exact endpoint repricing instead of duration approximation?**
With non-negative cash flows at positive times and `yield > -frequency`, bond price is strictly decreasing in yield. Repricing `[curve + spreadHi, curve + spreadLo]` directly preserves exact interval membership for a fixed curve without first-order Taylor error. Benchmark curve estimation error itself is separate.

## Fixed-Income & Engineering Choices

**How are coupon schedules and day counts handled?**
Schedules anchor backward from maturity so regular coupons equal `coupon / frequency` per 100 face and short first stubs are prorated against the full reference period. EOM anchors are recomputed from maturity and period index rather than stepping backward from truncated February dates. When `US_30_360` collapses positive remaining calendar time to zero (e.g., Aug 30 to Aug 31), actual/reference calendar days and the matching accrual complement keep discount time positive.

**How independent is the `DECIMAL128` reference pricer?**
`Pricer.reference` computes fractional discount factors via decimal `log`/`exp` series (avoiding `double` `Math.pow`) and reuses decimal division across regular periods. Because it shares `Schedule.periods`, an independent day-by-day date enumeration test in `PricerTest` and `AuditIntegrityTest` verifies the Microsoft `PRICE`/`YIELD` 20-payment and 18-payment cases directly.

**How is temporal leakage prevented?**
- `Ledger.asOf` filters by both `eventTime <= t` and `knowledgeTime <= t`, picking the highest visible revision and verifying snapshot integrity hashes.
- `Features.Context` derives all predictors from a single immutable snapshot and a curve stamped with its availability time; future curves or models raise typed errors (`CURVE_NOT_AVAILABLE_AS_OF`, `MODEL_NOT_AVAILABLE_AS_OF`).
- Training labels carry `knownAt` timestamps and are excluded from earlier expanding-window residual folds.
- Maven module boundaries and ArchUnit tests enforce that `engine` and `service` never import `eval` or `simulation`.

**How do shrinkage, ridge, and kNN work?**
- **Shrinkage:** Moment-estimated hierarchical partial pooling across rating, `rating:sector`, and issuer groups in `asinh(spread / 0.01)` space.
- **Ridge:** Regularized normal equations solved via Cholesky decomposition.
- **kNN:** Subject-excluding inverse-distance weighting over up to 4,000 cached training vectors with deterministic `(distance, bondId, time)` tie-breaking.

**How does the Mahalanobis OOD gate work?**
Training feature vectors are standardized, regularized with `0.1 * I` covariance shrinkage, and inverted to obtain a full Mahalanobis distance normalized by the training 99th percentile. Exceeding `maxOod` triggers `OUT_OF_DISTRIBUTION`.

**How do concurrency and integrity certificates work?**
`Valuator` holds an immutable `State` inside an `AtomicReference`. Each batch captures one state snapshot up front, sorts/collects deterministically independent of worker thread count, and hashes canonical length-prefixed bond, snapshot, feature, policy, and output fields with SHA-256. `Certificate.replay` recomputes features from raw contracts and ledger facts to confirm output parity.

**What happens at 10x scale?**
`Features.Context` indexes each snapshot once and caches kNN candidate vectors, bringing 1,800-bond feature + fit time to ~2.44s. Comparable peer selection remains `O(N^2)` and is the first candidate for rating-sector/maturity range indexing.

## Prequential Drift Monitoring

For each bond, `Trainer.assessDrift` takes its latest visible trade in the trailing 14-day window and reconstructs features at `eventTime - 1ns`, excluding the trade itself and any later curve points. A likelihood CUSUM tests a 10% nominal miss rate against a 30% alternative with threshold `log(N / 0.01)` (requiring at least 10 observations so larger universes do not inflate false alarms). Changing `alpha` in `/what-if` updates conformal ranks cleanly without clearing a latched drift flag.

## Live Modification Drills

1. **Adjust `alpha` via `POST /what-if`:** Observe wider nested intervals at `alpha = 0.05` vs `0.10` without retraining.
2. **Raise `nMin` above bucket size:** Observe `ABSTAIN` with `SMALL_CALIBRATION_BUCKET`.
3. **Add a custom `DayCount`:** Implement `DayCount` and `code()`, then add par, stub, leap-year, and monotonicity checks before wiring CSV parsing.
4. **Append a late fact correction:** Increment `revision` with a later `knowledgeTime`; earlier `asOf` snapshots and certificates remain byte-identical.
5. **Trigger a liquidity shock:** Compare zero raw stress coverage against 100% `DRIFT_RECALIBRATION_REQUIRED` abstention, then swap in a newly fitted post-shock `State` atomically.
