package io.yubi.engine;

import java.util.*;

/** Nelson-Siegel curve: bounded tau profile search, linear least squares for betas. */
public record Curve(
    double level, double slope, double curvature, double tau, java.time.Instant availableFrom) {
  /**
   * A manually supplied timeless curve; data-fitted curves must be stamped with their snapshot
   * time.
   */
  public Curve(double level, double slope, double curvature, double tau) {
    this(level, slope, curvature, tau, java.time.Instant.MIN);
  }

  public Curve asOf(java.time.Instant time) {
    return new Curve(level, slope, curvature, tau, time);
  }

  public Curve {
    Objects.requireNonNull(availableFrom);
    if (!Double.isFinite(level)
        || !Double.isFinite(slope)
        || !Double.isFinite(curvature)
        || !Double.isFinite(tau)
        || tau <= 0) throw new IllegalArgumentException("INVALID_CURVE");
  }

  public double yield(double years) {
    if (!Double.isFinite(years) || years < 0) throw new IllegalArgumentException("INVALID_TENOR");
    double x = Math.max(1e-8, years) / tau, a = -Math.expm1(-x) / x;
    return level + slope * a + curvature * (a - Math.exp(-x));
  }

  public static Curve fit(double[] years, double[] yields) {
    if (years.length != yields.length || years.length < 4)
      throw new IllegalArgumentException("INSUFFICIENT_CURVE");
    Curve best = null;
    double error = Double.POSITIVE_INFINITY;
    for (int step = 0; step < 160; step++) {
      double tau = 0.1 * Math.pow(200, step / 159.0);
      double[][] x = new double[years.length][3];
      for (int i = 0; i < years.length; i++) {
        if (!Double.isFinite(years[i]) || years[i] <= 0 || !Double.isFinite(yields[i]))
          throw new IllegalArgumentException("INVALID_CURVE");
        double z = years[i] / tau, a = -Math.expm1(-z) / z;
        x[i] = new double[] {1, a, a - Math.exp(-z)};
      }
      double[] b = Models.solve(x, yields, 1e-10);
      Curve c = new Curve(b[0], b[1], b[2], tau);
      double e = 0;
      for (int i = 0; i < years.length; i++) e += Math.pow(c.yield(years[i]) - yields[i], 2);
      if (e < error) {
        error = e;
        best = c;
      }
    }
    if (best == null) throw new IllegalArgumentException("CURVE_NUMERICAL_RANGE");
    return best;
  }
}
