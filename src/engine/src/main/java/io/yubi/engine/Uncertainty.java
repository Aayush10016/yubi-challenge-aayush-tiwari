package io.yubi.engine;

import java.util.*;

/** Normalized split conformal with finite-sample ranks; coverage requires exchangeability. */
public final class Uncertainty {
  private Uncertainty() {}

  public record Difficulty(double[] coefficients) {
    public Difficulty {
      coefficients = coefficients.clone();
    }

    @Override
    public double[] coefficients() {
      return coefficients.clone();
    }

    public double sigma(Features.Row r) {
      double[] x = inputs(r);
      double s = 0;
      for (int i = 0; i < x.length; i++) s += coefficients[i] * x[i];
      return Math.max(1e-4, Math.exp(Math.min(-1, Math.max(-12, s))));
    }
  }

  private static double[] inputs(Features.Row r) {
    return new double[] {
      1, Math.log1p(Math.min(r.age(), 365)), r.rating() / 10.0, 1 / Math.sqrt(1 + r.comparables())
    };
  }

  /** Expanding-window out-of-fold residuals. The initial block is never in its own fit. */
  public static Difficulty difficulty(String model, List<Models.Example> train) {
    List<double[]> x = new ArrayList<>();
    List<Double> y = new ArrayList<>();
    var frames = train.stream().map(e -> e.row().snapshot().time()).distinct().sorted().toList();
    for (var frame : frames) {
      var past =
          train.stream()
              .filter(e -> e.row().snapshot().time().isBefore(frame) && !e.knownAt().isAfter(frame))
              .toList();
      if (past.size() < 10) continue;
      Models.Model fitted = Models.fit(model, past);
      for (var e : train) {
        if (!e.row().snapshot().time().equals(frame)) continue;
        x.add(inputs(e.row()));
        y.add(Math.log(Math.max(1e-4, Math.abs(fitted.predict(e.row()) - e.spread()))));
      }
    }
    if (x.isEmpty()) return new Difficulty(new double[] {Math.log(0.005), 0, 0, 0});
    return new Difficulty(
        Models.solve(x.toArray(double[][]::new), y.stream().mapToDouble(v -> v).toArray(), 0.1));
  }

  public static final class Calibration {
    private final double[] pooled;
    private final Map<String, double[]> buckets;

    public Calibration(Models.Model m, Difficulty d, List<Models.Example> data) {
      Map<String, List<Double>> grouped = new TreeMap<>();
      List<Double> all = new ArrayList<>();
      for (var e : data) {
        double s = Math.abs(e.spread() - m.predict(e.row())) / d.sigma(e.row());
        if (!Double.isFinite(s) || s < 0)
          throw new IllegalArgumentException("INVALID_CALIBRATION_SCORE");
        all.add(s);
        grouped.computeIfAbsent(e.row().bucket(), k -> new ArrayList<>()).add(s);
      }
      pooled = all.stream().mapToDouble(x -> x).sorted().toArray();
      Map<String, double[]> temp = new TreeMap<>();
      grouped.forEach((k, v) -> temp.put(k, v.stream().mapToDouble(x -> x).sorted().toArray()));
      buckets = Map.copyOf(temp);
    }

    public int count(String bucket) {
      return buckets.getOrDefault(bucket, new double[0]).length;
    }

    public double quantile(String bucket, double alpha, int minimum) {
      return quantile(count(bucket) >= minimum ? buckets.get(bucket) : pooled, alpha);
    }

    public static double quantile(double[] sorted, double alpha) {
      if (!(alpha > 0 && alpha < 1)) throw new IllegalArgumentException("INVALID_ALPHA");
      int k = (int) Math.ceil((sorted.length + 1) * (1 - alpha));
      return k > sorted.length ? Double.POSITIVE_INFINITY : sorted[k - 1];
    }
  }

  /** Online state is separate from frozen split calibration. No shifted-distribution guarantee. */
  public record Adaptive(double target, double alpha, double cusum, boolean drift) {
    public Adaptive update(boolean missed) {
      double e = missed ? 1 : 0;
      double next = Math.max(0.001, Math.min(0.5, alpha + 0.01 * (target - e)));
      double c = Math.max(0, cusum + e - target - 0.02);
      return new Adaptive(target, next, c, drift || c > 4);
    }
  }
}
