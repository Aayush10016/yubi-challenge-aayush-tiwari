# Yubi Challenge — Illiquid Asset Valuation & Uncertainty Calibration

**Aayush Tiwari · VIT · 23BCE11572 · Problem 2**

Point-in-time inference engine for illiquid fixed-rate bullet bonds in Java 17. It combines bitemporal market snapshots, Nelson-Siegel benchmark curve fitting, credit-spread estimation, normalized Mondrian conformal intervals, exact monotone repricing, and explicit abstention under sparse support or regime drift.

## Quick Start

Prerequisites: Docker (Linux containers), GNU Make, and a POSIX shell (on Windows, Git Bash with `make` on `PATH`). No local Java or Maven installation is required for the containerized run:

```sh
make run
```

`make run` builds the pinned Temurin 17 container offline, executes five normal and five stress experiments (`--scale demo`), writes `out/report.html`, `out/results.json`, `out/benchmarks.json`, `out/timings.json`, and `out/make-timings.json`, and exits cleanly. Runtime networking is disabled, the HTML report is completely self-contained (no CDN or server needed), and Make maps the host UID/GID so bind-mounted `out/` artifacts remain writable.

On an Intel i5-11300H (Windows 11 / Docker Desktop WSL2, 4 active container CPUs, ~3.7 GiB RAM), a cold no-cache build plus demo run takes **33 seconds** (21s build + 12s runtime; ~9.79s application pipeline). To guarantee deterministic builds without Docker layer cache assumptions or slow online downloads, the repo includes a SHA-256-verified **55,248,022-byte build-tool archive** (`.mvn/build-cache.tar.gz`) containing Maven 3.9.9 and build-time plugins (inventoried in `docs/BUILD_TOOL_INVENTORY.md`). No third-party runtime libraries enter the batch JAR.

## Architecture & Data Flow

```text
CSV / seeded simulation
       |
append-only ledger -- asOf(eventTime & knowledgeTime)
       |
immutable snapshot -> Nelson-Siegel curve -> observable features
       |                                           |
contractual cash flows                       shrinkage / ridge / kNN
       |                                           |
monotone pricer       <- normalized Mondrian conformal interval
       |                                           |
price + interval + certificate <- support / OOD / CUSUM drift gates
       |
CLI -> offline HTML + JSON              optional Spring REST API
```

| Module | Responsibility | Runtime Dependencies |
|---|---|---|
| `core` | Bond contracts, schedules, day counts, pricing/risk, bitemporal ledger | JDK 17 only |
| `engine` | CSV validation, Nelson-Siegel curve, features, models, conformal/OOD/drift, certificates | `core` |
| `simulation` | Seeded synthetic fixed-income market generator | `core` |
| `eval` | Hidden truth oracle, experiments, benchmarks, scaling, HTML/JSON reports | `engine`, `simulation` |
| `cli` | Batch CLI (`evaluate`, `valuate`, `simulate`, `report`, `bench`, `serve`) | `eval` |
| `service` | Optional REST API + interactive dashboard | `engine`, Spring Boot 3.4.1 |

All source modules live under `src/` and tests under `tests/<module>`. Maven module boundaries and ArchUnit tests enforce that `engine` and `service` cannot import `eval` or `simulation` (preventing synthetic truth leakage).

## Conventions & Modeling Details

- **Fixed-income math:** Clean prices per 100 face; decimal yields/coupons; backward-anchored annual/semiannual/quarterly schedules with prorated short first stubs; six day-count conventions (`US_30_360`, `EURO_30_360`, `ACT_360`, `ACT_365F`, `ACT_ACT_ISDA`, `ACT_ACT_ICMA`), EOM anchoring, and business-day adjustment utilities (`UNADJUSTED`, `FOLLOWING`, `MODIFIED_FOLLOWING`). Valuation uses unadjusted contractual dates; long stubs, callable/floating bonds, and market ex-coupon rules are outside scope.
- **Numerical verification:** The double pricer is cross-checked against a `DECIMAL128` log/exp Taylor-series reference across 10,000 seeded bonds, plus independent day-by-day enumeration against Microsoft's `PRICE`/`YIELD` reference examples (`R1`: 20 payments, accrued 1.4375, clean price 94.63436162 within `5e-9`). If `US_30_360` collapses positive remaining calendar time to zero (e.g., Aug 30 to Aug 31), actual/reference days and the matching accrual complement preserve positive discount time.
- **Point-in-time & spread models:** `Ledger.asOf` filters on both `eventTime` and `knowledgeTime` and resolves logical fact revisions deterministically. Matched-maturity benchmark yields come from profiled Nelson-Siegel curves stamped with their snapshot time. Spreads are modeled in `asinh(spread / 0.01)` space using hierarchical shrinkage, Cholesky ridge, and subject-excluding kNN (capped at 4,000 candidates), with chronological validation selecting the active model.
- **Conformal calibration & gates:** Expanding-window out-of-fold residuals fit a positive difficulty scale `sigma` using strictly earlier frames whose labels were available. Normalized calibration scores use finite-sample Mondrian ranks `ceil((n + 1)(1 - alpha))`, returning infinity if out of range and abstaining below `minimumCalibration` in production. Spread intervals map exactly to `[P(curve + spreadHi), P(curve + spreadLo)]`. Support, staleness, regularized Mahalanobis OOD, and a prequential residual likelihood CUSUM gate emit `ABSTAIN` (`DRIFT_RECALIBRATION_REQUIRED` on detected regime shift).

## CSV Schema & CLI Usage

All CSV files are UTF-8, unquoted, with exact headers and no blank fields:

- `bonds.csv`: `id,issuer,rating,sector,secured,size,issue,maturity,coupon,frequency,dayCount,eom`
  - Example: `B1,ISS1,3,INFRA,true,500,2023-01-01,2030-01-01,0.08,2,US_30_360,false`
- `trades.csv`, `ratings.csv`, `curve.csv`: `id,revision,bondId,kind,eventTime,knowledgeTime,value,volume`
  - Timestamps use ISO-8601 UTC instants; `TRADE`/`QUOTE` values are decimal yields, `RATING` values are integers `1–10`, and `CURVE` rows use tenor-in-years as `bondId`.

Feature frames look back 150/120/90 days for training, 60 days for model selection, and 30 days for calibration (with observed labels arriving the next day and known within 7 days). After packaging locally, run custom datasets with:

```sh
java -jar src/cli/target/cli-1.0.0.jar valuate --input <dir> --asof <UTC-instant> --out <dir>
```

Available CLI subcommands: `evaluate`, `valuate`, `simulate`, `report`, `bench`, and `serve`.

## Tests, Benchmarks & Optional Service

With Java 17 installed locally:

- `make test` — Runs JUnit 5, jqwik property tests, and ArchUnit boundary checks across all modules.
- `make lint` — Verifies Google Java Format via Spotless.
- `make bench` — Runs five-seed metrics, warmed latency distributions, and matched 180 vs. 1,800-bond scaling checks.
- `make run-full` — Runs the 1,800-bond (`--scale full`) evaluation inside Docker with an explicit time guard.
- `make serve` — Builds and starts the local Spring Boot adapter on `127.0.0.1:8080` (reads `out/sample` by default; `POST /valuations`, `POST /what-if`, `GET /valuations/{id}`, `GET /certificates/{id}`, `GET /health`).

See `docs/BENCHMARKS.md` for full benchmark tables and scaling notes, `docs/DEFENSE_GUIDE.md` for mathematical and architectural design rationale, and `docs/evidence/` for retained JSON/HTML outputs.
