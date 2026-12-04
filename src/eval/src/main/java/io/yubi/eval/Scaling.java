package io.yubi.eval;

import io.yubi.core.*;
import io.yubi.engine.*;
import io.yubi.simulation.*;
import java.util.*;

/** Matched one-seed 1x/10x feature, fit and batch timing; no cache reuse between universes. */
public final class Scaling {
  private Scaling() {}

  public static Map<String, Object> run() {
    List<Map<String, Object>> scales = new ArrayList<>();
    for (int n : new int[] {180, 1800}) {
      long t = System.nanoTime();
      var data = Market.generate(42, n, false);
      double generation = (System.nanoTime() - t) / 1e9;
      t = System.nanoTime();
      var fitted = Experiment.fit(new Csv.Input(data.bonds(), new Ledger(data.facts())));
      double fit = (System.nanoTime() - t) / 1e9;
      t = System.nanoTime();
      var results =
          new Valuator(fitted.state()).batch(fitted.test(), Valuator.Policy.defaults(), 4);
      double batch = (System.nanoTime() - t) / 1e9;
      scales.add(
          Map.of(
              "bonds",
              n,
              "facts",
              data.facts().size(),
              "generationSeconds",
              generation,
              "featuresAndFitSeconds",
              fit,
              "batchSeconds",
              batch,
              "accepted",
              results.stream().filter(x -> x.status().equals("VALUED")).count(),
              "seed",
              42,
              "driftAssessment",
              Trainer.assessDrift(
                  fitted.state(),
                  new Csv.Input(data.bonds(), new Ledger(data.facts())),
                  Market.at(180))));
    }
    return Map.of(
        "scales",
        scales,
        "java",
        System.getProperty("java.runtime.version"),
        "os",
        System.getProperty("os.name"),
        "processors",
        Runtime.getRuntime().availableProcessors(),
        "limitation",
        "Single matched run; not a confidence interval. 1x precedes 10x, so JIT affects comparison.");
  }
}
