# Defense guide

Explain the pipeline in this order: visible observations, contractual cash flows, matched-maturity government yield, predicted credit spread, calibrated spread interval, exact repricing, evidence gate, integrity certificate.

## Mathematical choices

**Why spread space?** Government rates explain a large shared component of yields. Learning the residual lets credit, liquidity and stale-trade evidence enter a smaller model. This is a matched-maturity yield spread, not a cash-flow Z-spread or option-adjusted spread; callable and floating instruments are unsupported.

**Why conformal instead of Bayesian intervals?** Split conformal adds an empirical residual rank correction to any predictor without requiring a correct likelihood. It does not remove the need for representative calibration data. Bayesian posterior intervals would additionally require defensible priors and likelihood assumptions.

**What does the finite-sample statement say?** For exchangeable calibration and future scores, the order statistic at ceil((n+1)(1-alpha)) gives marginal coverage at least 1-alpha. A rank beyond n means an infinite interval. It does not authorize substituting the largest observed residual. Mondrian coverage additionally needs exchangeability within each prespecified group.

**Why normalized scores?** Difficulty varies with rating, staleness and support. An expanding-window out-of-fold residual regression estimates sigma before calibration; the calibration scores are absolute spread error divided by sigma. The positive floor prevents division by zero. Sigma is a fitted scale proxy, not a standard deviation estimate with a distributional guarantee.

**Why Mondrian?** Rating quality and trade age identify plausible differences in residual behavior. Small groups use pooled quantiles for diagnostics, while the production gate abstains when the requested minimum group size is unmet. Pooled coverage cannot be represented as group coverage.

**What breaks under shift?** The future residual rank ceases to be exchangeable with historical calibration ranks. Our abrupt synthetic shock demonstrates near-zero raw coverage for some models. A recent-observed-trade residual CUSUM, with an adaptive alpha diagnostic, latches a recalibration requirement. Predictions then abstain. No claim of restored coverage is made until a representative recalibration set exists. The ACI diagnostic is not a guarantee for arbitrary drift.

**Why not assert market coverage equals 90%?** Synthetic latent truth differs from the noisy observed trade labels used in calibration. Bonds share issuer factors, observations are chronological, and abstention selects a subset. Report realized marginal, bucket and accepted coverage separately. Binomial bands are useful diagnostics under independent trials, not valid certainty statements for this dependent panel. The separate exchangeable-score test checks the rank theorem under its actual assumptions.

**Why exact price mapping?** With nonnegative cash flows at positive future times and yield greater than minus coupon frequency, each discount term decreases with yield. Therefore [spreadLo, spreadHi] maps to [P(curve+spreadHi), P(curve+spreadLo)]. This preserves the membership event for a fixed benchmark and bond, without a duration approximation. Government curve estimation error is not automatically covered by spread calibration.

**How are coupon conventions handled?** The schedule is anchored backward from maturity. Regular coupons are coupon/frequency per unit face. First short stubs are prorated against a full reference coupon period. Accrued interest uses that reference period and the selected convention. EOM anchors are recomputed from maturity instead of repeatedly subtracting from truncated February dates. For the degenerate 30/360 case where positive remaining calendar time rounds to zero, actual/reference days provide a documented positive-time fallback and matching accrual complement.

**How independent is the decimal reference?** DECIMAL128 log/exp series replace double pow; consecutive regular discount factors reuse decimal division. It shares the contractual schedule with the fast pricer, so parity alone cannot detect a schedule error. A separate day-by-day reference-date enumeration independently checks the Microsoft example's twenty payments. The decimal calculation is high precision, not exact rational arithmetic: fractional powers require rounding.

## Engineering choices

**How is leakage prevented?** Ledger.asOf filters event time and knowledge time before selecting the highest visible revision. Snapshot facts are immutable and canonically ordered. Features accept a snapshot. Model selection uses the validation period, calibration uses a later period, and hidden truth is only scored in eval. Maven prevents engine and service from importing eval or simulation; ArchUnit checks engine dependencies too. Snapshot construction also validates both clocks, logical uniqueness and any supplied integrity hash. Examples retain label knowledge time. Data-fitted curves carry their snapshot time, and future models/curves cannot value earlier rows. Manually supplied curves are explicitly timeless assumptions; source authenticity still requires a trusted provider.

**How does shrinkage work?** Global transformed-spread mean is partially pooled through rating, rating-sector and issuer groups. Moment estimates of within-group noise and between-group variance determine the prior strength, with numerical bounds. Ridge uses regularized normal equations and Cholesky; kNN uses a deterministic bounded candidate set and excludes the subject bond.

**Why asinh?** It behaves approximately linearly near zero and logarithmically in the tails while allowing negative spreads. A stable signed-log expression avoids catastrophic cancellation for large negative inputs. Tail predictions are explicitly clipped to keep inverse transforms finite; this is a model limitation, not hidden market knowledge.

**How does OOD work?** Standardized features feed a shrinkage-regularized covariance matrix. A full Mahalanobis quadratic form is normalized by the training 99th-percentile distance. The live threshold is a multiple of that reference distance. This is a heuristic evidence gate; it is not an OOD probability.

**Why is Spring thin?** It only validates HTTP parameters, retrieves rows, invokes the same pure engine and returns results. The default build has no Spring runtime dependencies. The service profile downloads Spring separately and requires an existing CSV dataset.

**What does atomic replacement protect?** One immutable state contains the predictor, calibration, curve, OOD parameters, version and drift flag. Each batch captures one AtomicReference value, so a concurrent replacement cannot combine old and new pieces. Sorted input and ordered parallel collection make results independent of worker count.

**What does the certificate prove?** A SHA-256 integrity hash commits to the bond, snapshot identifier, numeric features, policy and canonical output. The snapshot hash commits to ordered visible facts. It is not a digital signature and does not authenticate the data provider. Replaying the same CSV, valuation time and algorithm reproduces the certificate; timings are separate. Independent third-party replay requires retaining those source data and this code revision.

**What happens at 10x?** Feature construction indexes each snapshot once by bond, trade, rating and activity, and caches immutable kNN vectors. Comparable candidate scanning remains approximately quadratic in universe size. Add rating-sector/maturity range indexes and issuer aggregates next. kNN is capped at the latest 4,000 training rows. The timing guard reports reduced seed repetitions; it never silently drops individual valuations or invariant checks. A full-scale run may exceed the demo budget.

## Modification drills

1. Change alpha through POST /what-if; the stored score arrays provide new finite-sample ranks without retraining. Verify nesting for unchanged gating policy.
2. Raise minimum calibration count; observe SMALL_CALIBRATION_BUCKET, rather than an invented narrow interval.
3. Add a day count: implement DayCount and its stable code(), document reference-period semantics, and add reference, stub, leap-year and monotonicity tests before wiring CSV parsing.
4. Add a late correction: same logical fact ID, higher revision, later knowledge time. Earlier snapshot identifiers and certificates must remain unchanged.
5. Introduce a liquidity shock: compare raw coverage with accepted coverage; explain why abstaining is preferable to falsely claiming calibrated prices.
6. Recalibrate: build a complete new state from representative post-shock observations, validate it independently, then atomically replace the old state. Never clear the drift latch by changing alpha alone.
7. Change the government curve: propagate through both matched-maturity spreads and exact repricing; distinguish benchmark error from model residual error.

## Freeze and SHA

A Git commit hashes its tree, which includes SUBMISSION.md. Inserting that commit's SHA changes the tree and therefore the commit. The authoritative final SHA must be recorded outside the hashed tree, in the coordinator/Google Form submission. Do not pretend a parent's SHA is the final SHA, amend the frozen commit, backdate commits, or push after 6 December 2026, 17:00 IST.

## Audited prequential monitoring

For each bond, take its latest visible trade in the last fourteen days and reconstruct features strictly before its event. The trade itself and later curve points are excluded. Score it with the frozen historical predictor/calibration. A likelihood CUSUM compares nominal 10% misses against a prespecified 30% alternative, with log(N/0.01) threshold for N candidate observations and a minimum of ten. This accounts for more monitoring opportunities at larger scale. The 1% interpretation requires a conditional miss-probability null that dependent split-conformal panels need not satisfy, so it is not a universal false-alarm guarantee. Adaptive-alpha scoring runs separately as a diagnostic; changing alpha cannot clear the production latch. This window is a bounded retrospective alert, not a persistent online trade-processing service.
