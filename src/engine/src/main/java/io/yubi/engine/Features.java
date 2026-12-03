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

  public static Row of(Bond bond, List<Bond> universe, Ledger.Snapshot snapshot, Curve curve) {
    LocalDate date = snapshot.time().atZone(ZoneOffset.UTC).toLocalDate();
    double maturity = ChronoUnit.DAYS.between(date, bond.maturity()) / 365.25;
    if (maturity <= 0) throw new IllegalArgumentException("MATURED_BOND");
    Map<String, Bond> bonds = new HashMap<>();
    for (Bond b : universe) bonds.put(b.id(), b);
    Map<String, Ledger.Fact> latest = new TreeMap<>();
    int c30 = 0, c90 = 0;
    double volume = 0, volume30 = 0;
    int rating = bond.rating();
    Instant ratingAt = Instant.MIN;
    Ledger.Fact quote = null;
    for (Ledger.Fact f : snapshot.facts()) {
      if (f.kind() == Ledger.Kind.RATING
          && f.bondId().equals(bond.id())
          && f.eventTime().isAfter(ratingAt)) {
        rating = (int) f.value();
        ratingAt = f.eventTime();
      }
      if (f.kind() == Ledger.Kind.QUOTE
          && f.bondId().equals(bond.id())
          && (quote == null || f.eventTime().isAfter(quote.eventTime()))) quote = f;
      if (f.kind() != Ledger.Kind.TRADE) continue;
      Ledger.Fact previous = latest.get(f.bondId());
      if (previous == null
          || f.eventTime().isAfter(previous.eventTime())
          || (f.eventTime().equals(previous.eventTime()) && f.id().compareTo(previous.id()) > 0))
        latest.put(f.bondId(), f);
      double age = Duration.between(f.eventTime(), snapshot.time()).toSeconds() / 86400.0;
      if (f.bondId().equals(bond.id())) {
        if (age <= 30) {
          c30++;
          volume30 += f.volume();
        }
        if (age <= 90) {
          c90++;
          volume += f.volume();
        }
      }
    }
    List<Double> peers = new ArrayList<>(), issuer = new ArrayList<>(), all = new ArrayList<>();
    for (var e : latest.entrySet()) {
      Bond other = bonds.get(e.getKey());
      if (other == null
          || other.id().equals(bond.id())
          || other.issue().isAfter(date)
          || !other.maturity().isAfter(date)) continue;
      double age =
          Duration.between(e.getValue().eventTime(), snapshot.time()).toSeconds() / 86400.0;
      if (age > 90) continue;
      double years = ChronoUnit.DAYS.between(date, other.maturity()) / 365.25;
      double spread = e.getValue().value() - curve.yield(years);
      all.add(spread);
      if (other.issuer().equals(bond.issuer())) issuer.add(spread);
      if (Math.abs(other.rating() - rating) <= 1
          && other.sector().equals(bond.sector())
          && Math.abs(years - maturity) < 5) peers.add(spread);
    }
    // Zero is only an absent-feature placeholder; zero peer support forces production abstention.
    double pooled = median(all, 0), comp = peers.size() >= 3 ? median(peers, pooled) : pooled;
    Ledger.Fact last = latest.get(bond.id());
    double age =
        last == null
            ? 1e6
            : Duration.between(last.eventTime(), snapshot.time()).toSeconds() / 86400.0;
    return new Row(
        bond,
        snapshot,
        maturity,
        rating,
        last == null ? comp : last.value() - curve.yield(maturity),
        age,
        c30,
        c90,
        volume30,
        volume,
        comp,
        peers.size(),
        issuer.size() >= 2 ? median(issuer, comp) : comp,
        quote == null ? comp : quote.value() - curve.yield(maturity));
  }

  public static double median(List<Double> values, double fallback) {
    if (values.isEmpty()) return fallback;
    double[] v = values.stream().mapToDouble(x -> x).sorted().toArray();
    return (v[(v.length - 1) / 2] + v[v.length / 2]) / 2;
  }
}
