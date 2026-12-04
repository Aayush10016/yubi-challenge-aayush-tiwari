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
            latest.values().stream().mapToDouble(Ledger.Fact::value).toArray())
        .asOf(snapshot.time());
  }

  public static List<Models.Example> labels(Csv.Input input, Instant frame) {
    var snap = input.ledger().asOf(frame);
    Curve c = curve(snap);
    Features.Context context = Features.context(input.bonds(), snap, c);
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
        Features.Row r = context.row(b);
        result.add(new Models.Example(r, f.value() - c.yield(r.maturity()), f.knowledgeTime()));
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
    Features.Context current = Features.context(input.bonds(), snapshot, c);
    List<Features.Row> rows =
        input.bonds().stream()
            .filter(b -> !b.issue().isAfter(date) && b.maturity().isAfter(date))
            .map(current::row)
            .toList();
    if (rows.isEmpty()) throw new Csv.InvalidInput("NO_LIVE_BONDS");
    return new Fitted(
        monitor(Valuator.train(best, train, cal, c), input, asOf),
        rows,
        List.copyOf(train),
        cal,
        best);
  }

  /** Observable prequential drift evidence; diagnostics do not restore coverage under shift. */
  public record DriftAssessment(
      int observations, int misses, double adaptiveAlpha, double cusum, boolean drift) {}

  /**
   * Compare each recent bond's latest observed trade with features strictly before its event.
   * Neither that trade nor a future curve point enters its own prediction. Labels are processed in
   * knowledge-time order, using an immutable model already available at the forecast time.
   */
  public static DriftAssessment assessDrift(Valuator.State state, Csv.Input input, Instant asOf) {
    Map<String, Ledger.Fact> latest = new TreeMap<>();
    for (var fact : input.ledger().asOf(asOf).facts())
      if (fact.kind() == Ledger.Kind.TRADE
          && !fact.eventTime().isBefore(asOf.minusSeconds(14 * 86400L)))
        latest.merge(
            fact.bondId(), fact, (a, b) -> a.eventTime().compareTo(b.eventTime()) >= 0 ? a : b);
    var observations =
        latest.values().stream()
            .sorted(
                Comparator.comparing(Ledger.Fact::knowledgeTime)
                    .thenComparing(Ledger.Fact::eventTime)
                    .thenComparing(Ledger.Fact::id))
            .toList();
    Map<String, Bond> bonds = new TreeMap<>();
    for (Bond b : input.bonds()) bonds.put(b.id(), b);
    Map<Instant, Features.Context> contexts =
        new LinkedHashMap<>(32, .75f, true) {
          @Override
          protected boolean removeEldestEntry(Map.Entry<Instant, Features.Context> e) {
            return size() > 32;
          }
        };
    Uncertainty.Adaptive adaptive = new Uncertainty.Adaptive(.1, .1, 0, false);
    int count = 0, misses = 0;
    // Likelihood CUSUM: null miss probability <= .1 versus a prespecified .3 alternative.
    // Union over at most N possible change points; do not reuse a fixed threshold at 10x.
    double logEvidence = 0;
    double alarmThreshold = Math.log(Math.max(1, observations.size()) / .01);
    boolean alarm = false;
    for (var observation : observations) {
      Bond bond = bonds.get(observation.bondId());
      Instant forecast = observation.eventTime().minusNanos(1);
      if (bond == null || forecast.isBefore(state.availableFrom())) continue;
      LocalDate date = forecast.atZone(ZoneOffset.UTC).toLocalDate();
      if (bond.issue().isAfter(date) || !bond.maturity().isAfter(date)) continue;
      var context = contexts.get(forecast);
      if (context == null) {
        var snapshot = input.ledger().asOf(forecast);
        context = Features.context(input.bonds(), snapshot, curve(snapshot));
        contexts.put(forecast, context);
      }
      var row = context.row(bond);
      double observedSpread = observation.value() - context.benchmark(row.maturity());
      double score =
          Math.abs(observedSpread - state.model().predict(row)) / state.difficulty().sigma(row);
      double q = state.calibration().quantile(row.bucket(), .1, 20);
      boolean missed = score > q;
      double adaptiveQ = state.calibration().quantile(row.bucket(), adaptive.alpha(), 20);
      adaptive = adaptive.update(score > adaptiveQ);
      logEvidence = Math.max(0, logEvidence + (missed ? Math.log(.3 / .1) : Math.log(.7 / .9)));
      alarm |= logEvidence >= alarmThreshold;
      count++;
      if (missed) misses++;
    }
    return new DriftAssessment(count, misses, adaptive.alpha(), logEvidence, count >= 10 && alarm);
  }

  /** Attach the prequential alert atomically to the otherwise unchanged fitted state. */
  public static Valuator.State monitor(Valuator.State s, Csv.Input input, Instant asOf) {
    var diagnostic = assessDrift(s, input, asOf);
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
        diagnostic.drift(),
        s.availableFrom());
  }
}
