package io.yubi.eval;

import io.yubi.core.*;
import io.yubi.engine.*;
import io.yubi.simulation.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/**
 * Chronological observed-label training, separate validation selection, calibration, oracle test.
 */
public final class Experiment {
  private Experiment() {}

  public record Fitted(
      Valuator.State state,
      List<Features.Row> test,
      List<Models.Example> training,
      List<Models.Example> calibration,
      String selected) {}

  public record Metric(
      long seed,
      boolean stress,
      String model,
      double alpha,
      int n,
      double spreadMaeBps,
      double spreadRmseBps,
      double priceMae,
      double priceRmse,
      double coverage,
      double priceCoverage,
      double width,
      double winkler,
      double pinball,
      double acceptedCoverage,
      double abstention,
      Map<String, Double> buckets) {}

  public static Curve curve(Ledger.Snapshot snapshot) {
    return Trainer.curve(snapshot);
  }

  public static List<Models.Example> labels(Csv.Input input, int day) {
    return Trainer.labels(input, Market.at(day));
  }

  public static Fitted fit(Csv.Input input) {
    return fit(input, Market.at(180));
  }

  public static Fitted fit(Csv.Input input, Instant asOf) {
    var f = Trainer.fit(input, asOf);
    return new Fitted(f.state(), f.test(), f.training(), f.calibration(), f.selected());
  }

  public static List<Metric> score(
      Csv.Input input, TruthStore truth, long seed, boolean stress, Fitted fitted) {
    List<Metric> metrics = new ArrayList<>();
    for (String model : List.of("last-trade", "median", "shrinkage", "ridge", "knn")) {
      Valuator.State state =
          Trainer.monitor(
              Valuator.train(
                  model, fitted.training(), fitted.calibration(), fitted.state().curve()),
              input,
              fitted.test().get(0).snapshot().time());
      for (double alpha : new double[] {0.2, 0.1, 0.05}) {
        double mae = 0,
            mse = 0,
            pm = 0,
            ps = 0,
            hit = 0,
            priceHit = 0,
            width = 0,
            winkler = 0,
            pinball = 0,
            accepted = 0,
            acceptedHit = 0;
        Map<String, double[]> groups = new TreeMap<>();
        for (Features.Row r : fitted.test()) {
          double benchmark = state.curve().yield(r.maturity());
          double actualYield =
              Market.government(180, r.bond(), stress) + truth.spread(r.bond(), 180);
          double actual = actualYield - benchmark,
              prediction = state.model().predict(r),
              error = prediction - actual;
          mae += Math.abs(error);
          mse += error * error;
          double w =
              state.calibration().quantile(r.bucket(), alpha, 20) * state.difficulty().sigma(r);
          double lo = prediction - w, hi = prediction + w;
          boolean covered = actual >= lo && actual <= hi;
          hit += covered ? 1 : 0;
          var flows = Pricer.flows(r.bond(), Market.START.plusDays(180));
          double actualP = Pricer.clean(flows, actualYield),
              predictionP = Pricer.clean(flows, benchmark + prediction);
          pm += Math.abs(predictionP - actualP);
          ps += Math.pow(predictionP - actualP, 2);
          double lowerP = Pricer.clean(flows, benchmark + hi),
              upperP = Pricer.clean(flows, benchmark + lo);
          priceHit += actualP >= lowerP && actualP <= upperP ? 1 : 0;
          width += upperP - lowerP;
          winkler +=
              upperP
                  - lowerP
                  + (actualP < lowerP ? 2 / alpha * (lowerP - actualP) : 0)
                  + (actualP > upperP ? 2 / alpha * (actualP - upperP) : 0);
          pinball += loss(actual - lo, alpha / 2) + loss(actual - hi, 1 - alpha / 2);
          var v = Valuator.value(state, r, new Valuator.Policy(alpha, 20, 3, 180, 8));
          if (v.status().equals("VALUED")) {
            accepted++;
            acceptedHit += covered ? 1 : 0;
          }
          double[] group = groups.computeIfAbsent(r.bucket(), k -> new double[2]);
          group[0] += covered ? 1 : 0;
          group[1]++;
        }
        int n = fitted.test().size();
        Map<String, Double> coverage = new TreeMap<>();
        groups.forEach((k, v) -> coverage.put(k, v[0] / v[1]));
        metrics.add(
            new Metric(
                seed,
                stress,
                model,
                alpha,
                n,
                mae / n * 1e4,
                Math.sqrt(mse / n) * 1e4,
                pm / n,
                Math.sqrt(ps / n),
                hit / n,
                priceHit / n,
                width / n,
                winkler / n,
                pinball / n,
                accepted == 0 ? Double.NaN : acceptedHit / accepted,
                1 - accepted / n,
                Map.copyOf(coverage)));
      }
    }
    return metrics;
  }

  private static double loss(double error, double tau) {
    return error * (tau - (error < 0 ? 1 : 0));
  }

  public static Map<String, Object> diagnostics(Fitted fitted, TruthStore truth) {
    List<Map<String, Object>> curve = new ArrayList<>(), widths = new ArrayList<>();
    for (double age : new double[] {7, 30, 60, 90, 180, 365}) {
      int accepted = 0, covered = 0;
      for (var row : fitted.test()) {
        var r = Valuator.value(fitted.state(), row, new Valuator.Policy(.1, 20, 3, age, 8));
        if (r.status().equals("VALUED")) {
          accepted++;
          double actual =
              Market.government(180, row.bond(), truth.stress())
                  + truth.spread(row.bond(), 180)
                  - fitted.state().curve().yield(row.maturity());
          if (actual >= r.spreadLower() && actual <= r.spreadUpper()) covered++;
        }
      }
      Map<String, Object> point = new TreeMap<>();
      point.put("maxAgeDays", age);
      point.put("abstention", 1 - accepted / (double) fitted.test().size());
      point.put("coverage", accepted == 0 ? null : covered / (double) accepted);
      point.put("accepted", accepted);
      curve.add(point);
    }
    for (var row : fitted.test()) {
      var r = Valuator.value(fitted.state(), row, Valuator.Policy.defaults());
      if (r.status().equals("VALUED"))
        widths.add(
            Map.of(
                "ageDays",
                row.age(),
                "width",
                r.upper() - r.lower(),
                "support",
                row.comparables()));
    }
    return Map.of(
        "coverageVsAbstention",
        curve,
        "widthVsStaleness",
        widths,
        "scope",
        "first ID seed only; conditional on acceptance, no formal selective guarantee");
  }
}
