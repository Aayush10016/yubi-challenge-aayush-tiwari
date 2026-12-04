package io.yubi.cli;

import io.yubi.core.*;
import io.yubi.engine.*;
import io.yubi.eval.*;
import io.yubi.simulation.*;
import java.nio.file.*;
import java.util.*;

/** Batch entry point. Default pipeline terminates; service is an optional separate artifact. */
public final class Main {
  private Main() {}

  public static void main(String[] args) {
    int code = execute(args);
    if (code != 0) System.exit(code);
  }

  static int execute(String[] args) {
    try {
      run(args);
      return 0;
    } catch (Exception error) {
      System.err.println(
          Json.of(
              Map.of(
                  "error",
                  String.valueOf(error.getMessage()),
                  "type",
                  error.getClass().getSimpleName())));
      return 2;
    }
  }

  private static void run(String[] args) throws Exception {
    String command = args.length == 0 ? "evaluate" : args[0];
    if (!List.of("simulate", "valuate", "evaluate", "report", "serve", "bench").contains(command))
      throw new IllegalArgumentException("UNKNOWN_COMMAND");
    Map<String, String> options = new HashMap<>();
    for (int i = 1; i < args.length; i += 2) {
      if (i + 1 >= args.length
          || !List.of("--scale", "--input", "--out", "--seed", "--asof").contains(args[i]))
        throw new IllegalArgumentException(
            "Usage: simulate|valuate|evaluate|report|serve [--scale demo|full] [--input dir] [--out dir] [--seed n]");
      if (options.putIfAbsent(args[i], args[i + 1]) != null)
        throw new IllegalArgumentException("DUPLICATE_OPTION: " + args[i]);
    }
    Set<String> allowed =
        switch (command) {
          case "simulate" -> Set.of("--scale", "--out", "--seed");
          case "bench" -> Set.of("--out");
          case "serve" -> Set.of("--input", "--asof");
          default -> Set.of("--scale", "--input", "--out", "--seed", "--asof");
        };
    for (String option : options.keySet())
      if (!allowed.contains(option))
        throw new IllegalArgumentException("OPTION_NOT_APPLICABLE: " + option);
    if (options.containsKey("--asof") && !options.containsKey("--input"))
      throw new IllegalArgumentException("--asof requires --input");
    if (command.equals("valuate") && !options.containsKey("--input"))
      throw new IllegalArgumentException("valuate requires --input");
    if (options.containsKey("--input")
        && (options.containsKey("--seed") || options.containsKey("--scale")))
      throw new IllegalArgumentException("--seed and --scale do not apply to reviewer input");
    String scale = options.getOrDefault("--scale", "demo");
    if (!List.of("demo", "full").contains(scale))
      throw new IllegalArgumentException("INVALID_SCALE");
    int count = scale.equals("demo") ? 180 : 1800;
    Path out = Path.of(options.getOrDefault("--out", "out"));
    Files.createDirectories(out);
    long seed = Long.parseLong(options.getOrDefault("--seed", "42"));
    if (command.equals("bench")) {
      Files.writeString(out.resolve("scaling.json"), Json.of(Scaling.run()) + "\n");
      System.out.println("Scaling evidence: " + out.resolve("scaling.json"));
      return;
    }
    if (command.equals("serve")) {
      Path service = Path.of("src/service/target/service-1.0.0.jar");
      if (!Files.exists(service))
        throw new IllegalArgumentException("Build the optional service profile first: make serve");
      List<String> serviceArgs =
          new ArrayList<>(
              List.of(
                  Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                  "-jar",
                  service.toString()));
      if (options.containsKey("--input"))
        serviceArgs.add("--yubi.input=" + Path.of(options.get("--input")).toAbsolutePath());
      if (options.containsKey("--asof")) serviceArgs.add("--yubi.asof=" + options.get("--asof"));
      int exit = new ProcessBuilder(serviceArgs).inheritIO().start().waitFor();
      if (exit != 0) throw new IllegalStateException("SERVICE_EXIT_" + exit);
      return;
    }
    if (command.equals("simulate")) {
      var market = Market.generate(seed, count, false);
      Csv.write(out.resolve("sample"), market.bonds(), market.facts());
      System.out.println("Sample CSV: " + out.resolve("sample"));
      return;
    }
    if (!List.of("evaluate", "valuate", "report").contains(command))
      throw new IllegalArgumentException("UNKNOWN_COMMAND");
    long started = System.nanoTime();
    Map<String, Double> timings = new TreeMap<>();
    List<Experiment.Metric> metrics = new ArrayList<>();
    Experiment.Fitted first = null;
    List<Valuator.Result> valuations = List.of();
    Map<String, Object> benchmark = Map.of();
    if (options.containsKey("--input")) {
      var input = Csv.read(Path.of(options.get("--input")));
      first =
          Experiment.fit(
              input,
              java.time.Instant.parse(options.getOrDefault("--asof", "2025-06-30T00:00:00Z")));
      valuations = new Valuator(first.state()).batch(first.test(), Valuator.Policy.defaults(), 4);
      benchmark = Benchmark.run(first);
    } else {
      experiments:
      for (int k = 0; k < 5; k++)
        for (boolean stress : new boolean[] {false, true}) {
          if ((System.nanoTime() - started) / 1e9 > 110 && k > 0) {
            System.err.println(
                "BUDGET_GUARD: seed repeats reduced; completedExperiments="
                    + metrics.size() / 15
                    + "; requestedExperiments=10");
            break experiments;
          }
          long phase = System.nanoTime();
          var market = Market.generate(seed + k, count, stress);
          Path sample =
              out.resolve(
                  k == 0 && !stress
                      ? "sample"
                      : "samples/seed-" + (seed + k) + (stress ? "-stress" : "-id"));
          Csv.write(sample, market.bonds(), market.facts());
          var input = Csv.read(sample);
          timings.merge("simulateAndCsv", (System.nanoTime() - phase) / 1e9, Double::sum);
          phase = System.nanoTime();
          var fitted = Experiment.fit(input);
          timings.merge("fit", (System.nanoTime() - phase) / 1e9, Double::sum);
          phase = System.nanoTime();
          metrics.addAll(
              Experiment.score(input, new TruthStore(seed + k, stress), seed + k, stress, fitted));
          timings.merge("score", (System.nanoTime() - phase) / 1e9, Double::sum);
          if (k == 0 && !stress) {
            first = fitted;
            valuations =
                new Valuator(fitted.state()).batch(fitted.test(), Valuator.Policy.defaults(), 4);
          }
          System.out.println(
              Json.of(
                  Map.of(
                      "phase",
                      "experiment",
                      "seed",
                      seed + k,
                      "stress",
                      stress,
                      "selected",
                      fitted.selected())));
        }
      long phase = System.nanoTime();
      benchmark = Benchmark.run(first);
      timings.put("benchmark", (System.nanoTime() - phase) / 1e9);
    }
    timings.put("pipelineBeforeReport", (System.nanoTime() - started) / 1e9);
    Report.write(
        out,
        metrics,
        valuations,
        benchmark,
        timings,
        first.selected(),
        options.containsKey("--input")
            ? Map.of()
            : Experiment.diagnostics(first, new TruthStore(seed, false)));
    System.out.println(
        Json.of(
            Map.of(
                "phase",
                "complete",
                "seconds",
                (System.nanoTime() - started) / 1e9,
                "report",
                out.resolve("report.html").toString())));
  }
}
