package io.yubi.engine;

import io.yubi.core.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

/** Immutable versioned engine state; each batch captures one atomic state before work starts. */
public final class Valuator {
  public record Policy(
      double alpha, int minimumCalibration, int minimumPeers, double maxAge, double maxOod) {
    public Policy {
      if (!(alpha > 0 && alpha < 1)
          || minimumCalibration < 1
          || minimumPeers < 0
          || !Double.isFinite(maxAge)
          || maxAge < 0
          || !Double.isFinite(maxOod)
          || maxOod <= 0) throw new IllegalArgumentException("INVALID_POLICY");
    }

    public static Policy defaults() {
      return new Policy(0.1, 20, 3, 180, 8);
    }
  }

  public record State(
      Models.Model model,
      Uncertainty.Difficulty difficulty,
      Uncertainty.Calibration calibration,
      Curve curve,
      String version,
      double[] mean,
      double[] sd,
      double[][] precision,
      double oodThreshold,
      boolean drift,
      Instant availableFrom) {
    public State {
      Objects.requireNonNull(availableFrom);
      mean = mean.clone();
      sd = sd.clone();
      precision = Arrays.stream(precision).map(double[]::clone).toArray(double[][]::new);
    }

    @Override
    public double[] mean() {
      return mean.clone();
    }

    @Override
    public double[] sd() {
      return sd.clone();
    }

    @Override
    public double[][] precision() {
      return Arrays.stream(precision).map(double[]::clone).toArray(double[][]::new);
    }

    public double ood(Features.Row r) {
      return distance(r.vector(), mean, sd, precision) / oodThreshold;
    }
  }

  public record Result(
      String id,
      String status,
      double point,
      double lower,
      double upper,
      double yield,
      double yieldLower,
      double yieldUpper,
      double spread,
      double spreadLower,
      double spreadUpper,
      double confidence,
      List<String> reasons,
      String snapshot,
      Instant valuationTime,
      String version,
      Policy policy,
      String certificate) {
    public Result {
      reasons = List.copyOf(reasons);
    }

    public String canonical() {
      return Canonical.fields(
          "RESULT-v2",
          id,
          status,
          Double.toHexString(point),
          Double.toHexString(lower),
          Double.toHexString(upper),
          Double.toHexString(yield),
          Double.toHexString(yieldLower),
          Double.toHexString(yieldUpper),
          Double.toHexString(spread),
          Double.toHexString(spreadLower),
          Double.toHexString(spreadUpper),
          Double.toHexString(confidence),
          reasons,
          snapshot,
          valuationTime,
          version,
          policy);
    }
  }

  private final AtomicReference<State> state;

  public Valuator(State initial) {
    state = new AtomicReference<>(initial);
  }

  public void replace(State next) {
    state.set(Objects.requireNonNull(next));
  }

  public State state() {
    return state.get();
  }

  public static State train(
      String model, List<Models.Example> train, List<Models.Example> cal, Curve curve) {
    Comparator<Models.Example> order =
        Comparator.comparing((Models.Example e) -> e.row().snapshot().time())
            .thenComparing(e -> e.row().bond().id());
    train = train.stream().sorted(order).toList();
    cal = cal.stream().sorted(order).toList();
    Models.Model m = Models.fit(model, train);
    Uncertainty.Difficulty d = Uncertainty.difficulty(model, train);
    int p = train.get(0).row().vector().length;
    double[] mean = new double[p], sd = new double[p];
    for (var e : train) {
      double[] x = e.row().vector();
      for (int i = 0; i < p; i++) mean[i] += x[i] / train.size();
    }
    for (var e : train) {
      double[] x = e.row().vector();
      for (int i = 0; i < p; i++) sd[i] += Math.pow(x[i] - mean[i], 2) / train.size();
    }
    for (int i = 0; i < p; i++) sd[i] = Math.max(0.01, Math.sqrt(sd[i]));
    double[][] covariance = new double[p][p];
    for (var e : train) {
      double[] x = e.row().vector();
      for (int i = 1; i < p; i++)
        for (int j = 1; j < p; j++)
          covariance[i][j] += (x[i] - mean[i]) / sd[i] * (x[j] - mean[j]) / sd[j] / train.size();
    }
    for (int i = 0; i < p; i++) covariance[i][i] += .1;
    double[][] precision = invert(covariance);
    double[] distances = new double[train.size()];
    for (int i = 0; i < train.size(); i++)
      distances[i] = distance(train.get(i).row().vector(), mean, sd, precision);
    Arrays.sort(distances);
    double threshold = Math.max(.1, distances[(int) Math.ceil(.99 * distances.length) - 1]);
    String version =
        Ledger.hash(
            Canonical.fields(
                "ENGINE-v1.1-audit",
                model,
                train.stream()
                    .map(
                        e ->
                            Canonical.fields(
                                e.row().snapshot().id(),
                                e.row().bond().canonical(),
                                Arrays.toString(e.row().vector()),
                                Double.toHexString(e.spread()),
                                e.knownAt()))
                    .toList(),
                cal.stream()
                    .map(
                        e ->
                            Canonical.fields(
                                e.row().snapshot().id(),
                                e.row().bond().canonical(),
                                Arrays.toString(e.row().vector()),
                                Double.toHexString(e.spread()),
                                e.knownAt()))
                    .toList(),
                curve));
    return new State(
        m,
        d,
        new Uncertainty.Calibration(m, d, cal),
        curve,
        version,
        mean,
        sd,
        precision,
        threshold,
        false,
        java.util.stream.Stream.concat(train.stream(), cal.stream())
            .map(Models.Example::knownAt)
            .max(Comparator.naturalOrder())
            .orElseThrow());
  }

  private static double distance(double[] x, double[] mean, double[] sd, double[][] precision) {
    double sum = 0;
    for (int i = 1; i < x.length; i++)
      for (int j = 1; j < x.length; j++)
        sum += (x[i] - mean[i]) / sd[i] * precision[i][j] * (x[j] - mean[j]) / sd[j];
    return Math.sqrt(Math.max(0, sum) / (x.length - 1));
  }

  private static double[][] invert(double[][] input) {
    int n = input.length;
    double[][] a = new double[n][n * 2];
    for (int i = 0; i < n; i++) {
      System.arraycopy(input[i], 0, a[i], 0, n);
      a[i][n + i] = 1;
    }
    for (int i = 0; i < n; i++) {
      double pivot = a[i][i];
      if (pivot <= 0) throw new IllegalArgumentException("SINGULAR_COVARIANCE");
      for (int k = 0; k < 2 * n; k++) a[i][k] /= pivot;
      for (int j = 0; j < n; j++)
        if (j != i) {
          double f = a[j][i];
          for (int k = 0; k < 2 * n; k++) a[j][k] -= f * a[i][k];
        }
    }
    double[][] out = new double[n][n];
    for (int i = 0; i < n; i++) System.arraycopy(a[i], n, out[i], 0, n);
    return out;
  }

  public Result value(Features.Row row, Policy policy) {
    return value(state.get(), row, policy);
  }

  public static Result value(State s, Features.Row r, Policy p) {
    if (r.snapshot().time().isBefore(s.availableFrom()))
      throw new IllegalArgumentException("MODEL_NOT_AVAILABLE_AS_OF");
    if (r.snapshot().time().isBefore(s.curve().availableFrom()))
      throw new IllegalArgumentException("CURVE_NOT_AVAILABLE_AS_OF");
    List<String> reasons = new ArrayList<>();
    int n = s.calibration.count(r.bucket());
    if (s.drift()) reasons.add("DRIFT_RECALIBRATION_REQUIRED");
    if (r.age() > p.maxAge()) reasons.add("STALE_QUOTE");
    if (r.comparables() < p.minimumPeers()) reasons.add("FEW_COMPARABLES");
    if (s.ood(r) > p.maxOod()) reasons.add("OUT_OF_DISTRIBUTION");
    if (n < p.minimumCalibration()) reasons.add("SMALL_CALIBRATION_BUCKET");
    double q = s.calibration.quantile(r.bucket(), p.alpha(), p.minimumCalibration());
    if (!Double.isFinite(q)) reasons.add("INSUFFICIENT_CALIBRATION");
    double spread = s.model.predict(r),
        w = q * s.difficulty.sigma(r),
        benchmark = s.curve.yield(r.maturity()),
        yield = benchmark + spread;
    Pricer.Flows f =
        Pricer.flows(r.bond(), r.snapshot().time().atZone(ZoneOffset.UTC).toLocalDate());
    double point = Double.NaN, lo = Double.NaN, hi = Double.NaN, confidence = 0;
    if (reasons.isEmpty() && yield - w > -r.bond().frequency()) {
      point = Pricer.clean(f, yield);
      lo = Pricer.clean(f, yield + w);
      hi = Pricer.clean(f, yield - w);
      confidence =
          Math.max(
              0,
              Math.min(
                  1,
                  (1 - Math.exp(-n / 30.0)) * Math.exp(-(hi - lo) / Math.max(1, Math.abs(point)))));
    } else if (reasons.isEmpty()) reasons.add("YIELD_OUTSIDE_DOMAIN");
    String status = reasons.isEmpty() ? "VALUED" : "ABSTAIN";
    if (!reasons.isEmpty()) {
      spread = Double.NaN;
      yield = Double.NaN;
      w = Double.NaN;
    }
    Result raw =
        new Result(
            r.bond().id(),
            status,
            point,
            lo,
            hi,
            yield,
            yield - w,
            yield + w,
            spread,
            spread - w,
            spread + w,
            confidence,
            reasons,
            r.snapshot().id(),
            r.snapshot().time(),
            s.version,
            p,
            "");
    String cert =
        Ledger.hash(
            Canonical.fields(
                "VALUATION-v2",
                r.bond().canonical(),
                r.snapshot().id(),
                Arrays.toString(r.vector()),
                p,
                raw.canonical()));
    return new Result(
        raw.id,
        raw.status,
        point,
        lo,
        hi,
        yield,
        yield - w,
        yield + w,
        spread,
        spread - w,
        spread + w,
        confidence,
        reasons,
        raw.snapshot,
        raw.valuationTime,
        raw.version,
        p,
        cert);
  }

  public List<Result> batch(List<Features.Row> rows, Policy p, int threads) {
    if (threads < 1) throw new IllegalArgumentException("INVALID_THREADS");
    State captured = state.get();
    var sorted = rows.stream().sorted(Comparator.comparing(r -> r.bond().id())).toList();
    if (threads == 1) return sorted.stream().map(r -> value(captured, r, p)).toList();
    ForkJoinPool pool = new ForkJoinPool(threads);
    try {
      return pool.submit(
              () ->
                  IntStream.range(0, sorted.size())
                      .parallel()
                      .mapToObj(i -> value(captured, sorted.get(i), p))
                      .toList())
          .get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    } catch (ExecutionException e) {
      throw new IllegalStateException(e.getCause());
    } finally {
      pool.shutdown();
    }
  }
}
