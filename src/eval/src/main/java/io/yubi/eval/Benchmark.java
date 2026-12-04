package io.yubi.eval;

import io.yubi.core.*;
import io.yubi.engine.*;
import java.util.*;

/** Custom harness: warmup, fixed iterations, nearest-rank percentiles. Numbers are diagnostics. */
public final class Benchmark {
  private Benchmark() {}

  private static volatile double sink;

  public static Map<String, Object> run(Experiment.Fitted fitted) {
    var row = fitted.test().get(0);
    var flows =
        Pricer.flows(
            row.bond(), row.snapshot().time().atZone(java.time.ZoneOffset.UTC).toLocalDate());
    for (int i = 0; i < 3000; i++) sink = Pricer.clean(flows, 0.08);
    Map<String, Object> result = new TreeMap<>();
    int count = 100000;
    long t = System.nanoTime();
    for (int i = 0; i < count; i++) sink = Pricer.clean(flows, 0.08 + i * 1e-9);
    result.put("doublePricesPerSecond", count / ((System.nanoTime() - t) / 1e9));
    for (int i = 0; i < 100; i++) sink = Pricer.reference(flows, 0.08).doubleValue();
    t = System.nanoTime();
    for (int i = 0; i < 500; i++) sink = Pricer.reference(flows, 0.08 + i * 1e-9).doubleValue();
    result.put("decimalPricesPerSecond", 500 / ((System.nanoTime() - t) / 1e9));
    var engine = new Valuator(fitted.state());
    for (int i = 0; i < 300; i++) engine.value(row, Valuator.Policy.defaults());
    long[] latency = new long[1000];
    for (int i = 0; i < latency.length; i++) {
      t = System.nanoTime();
      engine.value(fitted.test().get(i % fitted.test().size()), Valuator.Policy.defaults());
      latency[i] = System.nanoTime() - t;
    }
    result.put("singleValuationMicros", percentiles(latency, 1000));
    List<Features.Row> batch = new ArrayList<>();
    for (int i = 0; i < 10000; i++) batch.add(fitted.test().get(i % fitted.test().size()));
    engine.batch(batch, Valuator.Policy.defaults(), 4);
    long[] batches = new long[7];
    for (int i = 0; i < batches.length; i++) {
      t = System.nanoTime();
      engine.batch(batch, Valuator.Policy.defaults(), 4);
      batches[i] = System.nanoTime() - t;
    }
    result.put("batch10000Millis", percentiles(batches, 1e6));
    result.put(
        "environment",
        Map.of(
            "java",
            System.getProperty("java.runtime.version"),
            "vm",
            System.getProperty("java.vm.name"),
            "os",
            System.getProperty("os.name") + " " + System.getProperty("os.arch"),
            "processors",
            Runtime.getRuntime().availableProcessors(),
            "inputSnapshot",
            row.snapshot().id(),
            "batchThreads",
            4,
            "batchRepeats",
            7,
            "warmupValuations",
            300));
    return result;
  }

  private static Map<String, Double> percentiles(long[] values, double divisor) {
    Arrays.sort(values);
    Map<String, Double> out = new TreeMap<>();
    for (int p : new int[] {50, 95, 99})
      out.put("p" + p, values[(int) Math.ceil(values.length * p / 100.0) - 1] / divisor);
    return out;
  }
}
