package io.yubi.engine;

import io.yubi.core.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** All observable predictors are obtained from a point-in-time snapshot; no truth API. */
public final class Features {
  private Features() {}

  public record Row(
      Bond bond,
      Ledger.Snapshot snapshot,
      double maturity,
      int rating,
      double lastSpread,
      double age,
      int count30,
      int count90,
      double volume30,
      double volume90,
      double comparableMedian,
      int comparables,
      double issuerMedian,
      double quoteSpread) {
    public double[] vector() {
      return new double[] {
        1,
        rating / 10.0,
        maturity / 20,
        bond.coupon(),
        Math.log1p(bond.size()) / 20,
        Math.min(age, 365) / 365,
        Math.log1p(count90) / 5,
        Math.log1p(count30) / 5,
        Math.log1p(volume30) / 10,
        Math.log1p(volume90) / 10,
        bond.secured() ? 1 : 0,
        lastSpread,
        comparableMedian,
        issuerMedian,
        quoteSpread,
        bond.sector().equals("FINANCE") ? 1 : 0,
        bond.sector().equals("INFRA") ? 1 : 0
      };
    }

    public String bucket() {
      return (rating <= 3 ? "HIGH" : "LOW") + "_" + (age <= 30 ? "FRESH" : "STALE");
    }
  }

  /** Build a reusable immutable index once for a point-in-time snapshot and benchmark curve. */
  public static Context context(List<Bond> universe, Ledger.Snapshot snapshot, Curve curve) {
    return new Context(universe, snapshot, curve);
  }

  /** Convenience path for a single query; batch callers should reuse context(). */
  public static Row of(Bond bond, List<Bond> universe, Ledger.Snapshot snapshot, Curve curve) {
    return context(universe, snapshot, curve).row(bond);
  }

  /** Canonical point-in-time indexes; current ratings apply to both the subject and its peers. */
  public static final class Context {
    private record Peer(Bond bond, int rating, double years, double spread) {}

    private final Ledger.Snapshot snapshot;
    private final Curve curve;
    private final LocalDate date;
    private final Map<String, Bond> bonds;
    private final Map<String, Ledger.Fact> latest, quotes, ratings;
    private final Map<String, double[]> activity;
    private final List<Peer> peers, pool;
    private final Map<String, Integer> poolIndex;

    private Context(List<Bond> universe, Ledger.Snapshot snapshot, Curve curve) {
      this.snapshot = Objects.requireNonNull(snapshot);
      this.curve = Objects.requireNonNull(curve);
      if (snapshot.time().isBefore(curve.availableFrom()))
        throw new IllegalArgumentException("CURVE_NOT_AVAILABLE_AS_OF");
      date = snapshot.time().atZone(ZoneOffset.UTC).toLocalDate();
      Map<String, Bond> contracts = new TreeMap<>();
      for (Bond b : universe)
        if (contracts.putIfAbsent(b.id(), b) != null)
          throw new IllegalArgumentException("DUPLICATE_BOND");
      bonds = Map.copyOf(contracts);
      Map<String, Ledger.Fact> trades = new TreeMap<>(), q = new TreeMap<>(), r = new TreeMap<>();
      Map<String, double[]> counts = new TreeMap<>();
      for (var fact : snapshot.facts()) {
        if (fact.kind() == Ledger.Kind.RATING) {
          r.merge(fact.bondId(), fact, Context::newer);
          continue;
        }
        if (fact.kind() == Ledger.Kind.QUOTE) {
          q.merge(fact.bondId(), fact, Context::newer);
          continue;
        }
        if (fact.kind() != Ledger.Kind.TRADE) continue;
        trades.merge(fact.bondId(), fact, Context::newer);
        double age = Duration.between(fact.eventTime(), snapshot.time()).toMillis() / 86400000.0;
        double[] c = counts.computeIfAbsent(fact.bondId(), k -> new double[4]);
        if (age <= 30) {
          c[0]++;
          c[2] += fact.volume();
        }
        if (age <= 90) {
          c[1]++;
          c[3] += fact.volume();
        }
        if (!Double.isFinite(c[2]) || !Double.isFinite(c[3]))
          throw new IllegalArgumentException("ACTIVITY_NUMERICAL_RANGE");
      }
      latest = Map.copyOf(trades);
      quotes = Map.copyOf(q);
      ratings = Map.copyOf(r);
      activity = Map.copyOf(counts);
      List<Peer> eligible = new ArrayList<>();
      for (var e : trades.entrySet()) {
        Bond b = bonds.get(e.getKey());
        if (b == null
            || b.issue().isAfter(date)
            || !b.maturity().isAfter(date)
            || Duration.between(e.getValue().eventTime(), snapshot.time())
                    .compareTo(Duration.ofDays(90))
                > 0) continue;
        double years = ChronoUnit.DAYS.between(date, b.maturity()) / 365.25;
        double spread = e.getValue().value() - curve.yield(years);
        if (!Double.isFinite(spread)) throw new IllegalArgumentException("SPREAD_NUMERICAL_RANGE");
        eligible.add(new Peer(b, rating(b), years, spread));
      }
      peers = List.copyOf(eligible);
      pool =
          eligible.stream()
              .sorted(Comparator.comparingDouble(Peer::spread).thenComparing(p -> p.bond().id()))
              .toList();
      Map<String, Integer> index = new HashMap<>();
      for (int i = 0; i < pool.size(); i++) index.put(pool.get(i).bond().id(), i);
      poolIndex = Map.copyOf(index);
    }

    private static Ledger.Fact newer(Ledger.Fact a, Ledger.Fact b) {
      int c = a.eventTime().compareTo(b.eventTime());
      if (c == 0) c = a.knowledgeTime().compareTo(b.knowledgeTime());
      if (c == 0) c = a.id().compareTo(b.id());
      return c >= 0 ? a : b;
    }

    private int rating(Bond b) {
      var fact = ratings.get(b.id());
      int value = fact == null ? b.rating() : (int) fact.value();
      if (value < 1 || value > 10 || (fact != null && fact.value() != value))
        throw new IllegalArgumentException("INVALID_RATING");
      return value;
    }

    private double pooledWithout(String id) {
      int removed = poolIndex.getOrDefault(id, -1), n = pool.size() - (removed < 0 ? 0 : 1);
      if (n == 0) return 0;
      int a = (n - 1) / 2, b = n / 2;
      if (removed >= 0) {
        if (a >= removed) a++;
        if (b >= removed) b++;
      }
      return pool.get(a).spread() / 2 + pool.get(b).spread() / 2;
    }

    /** Benchmark rate from this historical context, never the current valuation curve. */
    public double benchmark(double maturity) {
      return curve.yield(maturity);
    }

    /**
     * Contract must belong to this immutable universe; all observations are already clock-filtered.
     */
    public Row row(Bond bond) {
      if (!bond.equals(bonds.get(bond.id())))
        throw new IllegalArgumentException("CONTRACT_CONTEXT_MISMATCH");
      double years = ChronoUnit.DAYS.between(date, bond.maturity()) / 365.25;
      if (bond.issue().isAfter(date) || years <= 0)
        throw new IllegalArgumentException("INVALID_SETTLEMENT");
      int rating = rating(bond);
      List<Double> comparable = new ArrayList<>(), issuer = new ArrayList<>();
      for (Peer peer : peers) {
        Bond other = peer.bond();
        if (other.id().equals(bond.id())) continue;
        if (other.issuer().equals(bond.issuer())) issuer.add(peer.spread());
        if (Math.abs(peer.rating() - rating) <= 1
            && other.sector().equals(bond.sector())
            && Math.abs(peer.years() - years) < 5) comparable.add(peer.spread());
      }
      double pooled = pooledWithout(bond.id()),
          comp = comparable.size() >= 3 ? median(comparable, pooled) : pooled;
      var last = latest.get(bond.id());
      var quote = quotes.get(bond.id());
      double age =
          last == null
              ? 1e6
              : Duration.between(last.eventTime(), snapshot.time()).toMillis() / 86400000.0;
      double[] c = activity.getOrDefault(bond.id(), new double[4]);
      double benchmark = curve.yield(years);
      return new Row(
          bond,
          snapshot,
          years,
          rating,
          last == null ? comp : last.value() - benchmark,
          age,
          (int) c[0],
          (int) c[1],
          c[2],
          c[3],
          comp,
          comparable.size(),
          issuer.size() >= 2 ? median(issuer, comp) : comp,
          quote == null ? comp : quote.value() - benchmark);
    }
  }

  /** Exact midpoint median; overflow-safe averaging and explicit fallback for absent evidence. */
  public static double median(List<Double> values, double fallback) {
    if (values.isEmpty()) return fallback;
    double[] v = values.stream().mapToDouble(x -> x).sorted().toArray();
    return v[(v.length - 1) / 2] / 2 + v[v.length / 2] / 2;
  }
}
