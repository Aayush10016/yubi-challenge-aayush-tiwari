package io.yubi.engine;

import io.yubi.core.*;
import java.time.*;
import java.util.*;

/**
 * Historical observed-label fitting; calendar-relative periods are explicit and never use test
 * truth.
 */
public final class Trainer {
  private Trainer() {}

  public record Fitted(
      Valuator.State state,
      List<Features.Row> test,
      List<Models.Example> training,
      List<Models.Example> calibration,
      String selected) {}

  public static Curve curve(Ledger.Snapshot snapshot) {
    Map<Double, Ledger.Fact> latest = new TreeMap<>();
    for (var f : snapshot.facts())
      if (f.kind() == Ledger.Kind.CURVE) {
        double t = Double.parseDouble(f.bondId());
        latest.merge(t, f, (a, b) -> a.eventTime().isAfter(b.eventTime()) ? a : b);
      }
    return Curve.fit(
        latest.keySet().stream().mapToDouble(x -> x).toArray(),
        latest.values().stream().mapToDouble(Ledger.Fact::value).toArray());
  }

  public static List<Models.Example> labels(Csv.Input input, Instant frame) {
    var snap = input.ledger().asOf(frame);
    Curve c = curve(snap);
    Map<String, Ledger.Fact> labels = new TreeMap<>();
    Instant cutoff = frame.plusSeconds(7 * 86400L);
    for (var f : input.ledger().asOf(cutoff).facts())
      if (f.kind() == Ledger.Kind.TRADE
          && f.eventTime().isAfter(frame)
          && !f.eventTime().isAfter(frame.plusSeconds(86400)))
        labels.merge(f.bondId(), f, (a, b) -> a.eventTime().isBefore(b.eventTime()) ? a : b);
    List<Models.Example> result = new ArrayList<>();
    for (Bond b : input.bonds()) {
      var f = labels.get(b.id());
      if (f != null
          && !b.issue().isAfter(frame.atZone(ZoneOffset.UTC).toLocalDate())
          && b.maturity().isAfter(frame.atZone(ZoneOffset.UTC).toLocalDate())) {
        Features.Row r = Features.of(b, input.bonds(), snap, c);
        result.add(new Models.Example(r, f.value() - c.yield(r.maturity())));
      }
    }
    return List.copyOf(result);
  }

  public static Fitted fit(Csv.Input input, Instant asOf) {
    List<Models.Example> train = new ArrayList<>();
    for (int age : new int[] {150, 120, 90})
      train.addAll(labels(input, asOf.minusSeconds(age * 86400L)));
    List<Models.Example> validation = labels(input, asOf.minusSeconds(60 * 86400L)),
        cal = labels(input, asOf.minusSeconds(30 * 86400L));
    if (train.size() < 20 || validation.isEmpty() || cal.isEmpty())
      throw new Csv.InvalidInput(
          "INSUFFICIENT_HISTORY: need historical labels at asOf minus 150,120,90,60,30 days plus one day (known within seven days)");
    String best = null;
    double error = Double.POSITIVE_INFINITY;
    for (String name : List.of("shrinkage", "ridge", "knn")) {
      var model = Models.fit(name, train);
      double e =
          validation.stream()
              .mapToDouble(x -> Math.abs(model.predict(x.row()) - x.spread()))
              .average()
              .orElseThrow();
      if (e < error) {
        error = e;
        best = name;
      }
    }
    var snapshot = input.ledger().asOf(asOf);
    Curve c = curve(snapshot);
    LocalDate date = asOf.atZone(ZoneOffset.UTC).toLocalDate();
    List<Features.Row> rows =
        input.bonds().stream()
            .filter(b -> !b.issue().isAfter(date) && b.maturity().isAfter(date))
            .map(b -> Features.of(b, input.bonds(), snapshot, c))
            .toList();
    if (rows.isEmpty()) throw new Csv.InvalidInput("NO_LIVE_BONDS");
    return new Fitted(
        monitor(Valuator.train(best, train, cal, c), rows), rows, List.copyOf(train), cal, best);
  }

  /**
   * Recent observable trade residual CUSUM. Selection and shared issuers prevent a coverage claim.
   */
  public static Valuator.State monitor(Valuator.State s, List<Features.Row> rows) {
    Uncertainty.Adaptive adaptive = new Uncertainty.Adaptive(.1, .1, 0, false);
    int count = 0;
    for (var r :
        rows.stream()
            .sorted(
                Comparator.comparingDouble(Features.Row::age)
                    .reversed()
                    .thenComparing(r -> r.bond().id()))
            .toList()) {
      if (r.age() > 14) continue;
      double score = Math.abs(r.lastSpread() - s.model().predict(r)) / s.difficulty().sigma(r);
      double q = s.calibration().quantile(r.bucket(), adaptive.alpha(), 20);
      adaptive = adaptive.update(score > q);
      count++;
    }
    boolean drift = count >= 10 && adaptive.drift();
    return new Valuator.State(
        s.model(),
        s.difficulty(),
        s.calibration(),
        s.curve(),
        s.version(),
        s.mean(),
        s.sd(),
        s.precision(),
        s.oodThreshold(),
        drift);
  }
}
