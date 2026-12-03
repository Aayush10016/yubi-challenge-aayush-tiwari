package io.yubi.engine;

import java.util.*;

/** Pure JDK spread models. Targets use asinh(spread/100bp), permitting negative spreads. */
public final class Models {
  private Models() {}

  public record Example(Features.Row row, double spread) {}

  public interface Model {
    double predict(Features.Row row);

    String name();
  }

  public static double transform(double s) {
    double x = s / 0.01;
    return Math.copySign(Math.log(Math.abs(x) + Math.hypot(x, 1)), x);
  }

  public static double inverse(double t) {
    return Math.sinh(Math.max(-8, Math.min(8, t))) * 0.01;
  }

  public static Model fit(String name, List<Example> examples) {
    if (examples.isEmpty()) throw new IllegalArgumentException("NO_TRAINING_DATA");
    List<Example> data =
        examples.stream()
            .sorted(
                Comparator.comparing((Example e) -> e.row().snapshot().time())
                    .thenComparing(e -> e.row().bond().id()))
            .toList();
    if (name.equals("last-trade"))
      return new Model() {
        public String name() {
          return name;
        }

        public double predict(Features.Row r) {
          return r.lastSpread();
        }
      };
    if (name.equals("median"))
      return new Model() {
        public String name() {
          return name;
        }

        public double predict(Features.Row r) {
          return r.comparableMedian();
        }
      };
    if (name.equals("shrinkage")) {
      double mean = data.stream().mapToDouble(e -> transform(e.spread())).average().orElseThrow();
      Map<String, double[]> groups = new TreeMap<>();
      for (Example e : data)
        for (String key : keys(e.row())) {
          double[] g = groups.computeIfAbsent(key, k -> new double[3]);
          double y = transform(e.spread());
          g[0] += y;
          g[1]++;
          g[2] += y * y;
        }
      Map<Character, Double> strength = new TreeMap<>();
      for (char level : new char[] {'R', 'S', 'I'}) {
        double within = 0, dof = 0, between = 0, inverseN = 0, count = 0;
        for (var entry : groups.entrySet())
          if (entry.getKey().charAt(0) == level) {
            double[] g = entry.getValue();
            within += Math.max(0, g[2] - g[0] * g[0] / g[1]);
            dof += Math.max(0, g[1] - 1);
            between += Math.pow(g[0] / g[1] - mean, 2);
            inverseN += 1 / g[1];
            count++;
          }
        double noise = within / Math.max(1, dof),
            prior =
                Math.max(
                    1e-6, between / Math.max(1, count) - noise * inverseN / Math.max(1, count));
        strength.put(level, Math.max(2, Math.min(100, noise / prior)));
      }
      return new Model() {
        public String name() {
          return name;
        }

        public double predict(Features.Row r) {
          double mu = mean;
          for (String key : keys(r)) {
            double[] g = groups.get(key);
            double k = strength.get(key.charAt(0));
            if (g != null) mu = (g[0] + k * mu) / (g[1] + k);
          }
          return inverse(mu);
        }
      };
    }
    if (name.equals("ridge")) {
      double[][] x = data.stream().map(e -> e.row().vector()).toArray(double[][]::new);
      double[] y = data.stream().mapToDouble(e -> transform(e.spread())).toArray();
      double[] b = solve(x, y, 0.03);
      return new Model() {
        public String name() {
          return name;
        }

        public double predict(Features.Row r) {
          double[] v = r.vector();
          double t = 0;
          for (int i = 0; i < b.length; i++) t += b[i] * v[i];
          return inverse(t);
        }
      };
    }
    if (!name.equals("knn")) throw new IllegalArgumentException("UNKNOWN_MODEL");
    // Deterministic bounded candidate set: cap affects approximation, never truth or calibration
    // checks.
    List<Example> candidates =
        data.size() <= 4000 ? data : data.subList(data.size() - 4000, data.size());
    return new Model() {
      public String name() {
        return name;
      }

      public double predict(Features.Row r) {
        record Neighbor(double distance, double value) {}
        ;
        PriorityQueue<Neighbor> heap =
            new PriorityQueue<>(Comparator.comparingDouble(Neighbor::distance).reversed());
        double[] x = r.vector();
        for (Example e : candidates) {
          if (e.row().bond().id().equals(r.bond().id())) continue;
          double[] v = e.row().vector();
          double d = 0;
          for (int j = 1; j < v.length; j++) d += Math.pow(v[j] - x[j], 2);
          heap.add(new Neighbor(d, transform(e.spread())));
          if (heap.size() > 15) heap.poll();
        }
        double sum = 0, w = 0;
        List<Neighbor> sorted = new ArrayList<>(heap);
        sorted.sort(
            Comparator.comparingDouble(Neighbor::distance).thenComparingDouble(Neighbor::value));
        for (Neighbor n : sorted) {
          double a = 1 / (1e-4 + n.distance());
          sum += a * n.value();
          w += a;
        }
        return w == 0 ? r.comparableMedian() : inverse(sum / w);
      }
    };
  }

  private static List<String> keys(Features.Row r) {
    return List.of("R" + r.rating(), "S" + r.rating() + r.bond().sector(), "I" + r.bond().issuer());
  }

  /** Cholesky solution of regularized normal equations; intercept receives tiny stabilization. */
  public static double[] solve(double[][] x, double[] y, double lambda) {
    int p = x[0].length;
    double[][] a = new double[p][p];
    double[] b = new double[p];
    for (int i = 0; i < x.length; i++)
      for (int j = 0; j < p; j++) {
        b[j] += x[i][j] * y[i];
        for (int k = 0; k < p; k++) a[j][k] += x[i][j] * x[i][k];
      }
    for (int j = 0; j < p; j++) a[j][j] += j == 0 ? 1e-10 : lambda;
    double[][] l = new double[p][p];
    for (int i = 0; i < p; i++)
      for (int j = 0; j <= i; j++) {
        double s = a[i][j];
        for (int k = 0; k < j; k++) s -= l[i][k] * l[j][k];
        l[i][j] = i == j ? Math.sqrt(Math.max(s, 1e-15)) : s / l[j][j];
      }
    double[] z = new double[p], result = new double[p];
    for (int i = 0; i < p; i++) {
      double s = b[i];
      for (int k = 0; k < i; k++) s -= l[i][k] * z[k];
      z[i] = s / l[i][i];
    }
    for (int i = p - 1; i >= 0; i--) {
      double s = z[i];
      for (int k = i + 1; k < p; k++) s -= l[k][i] * result[k];
      result[i] = s / l[i][i];
    }
    return result;
  }
}
