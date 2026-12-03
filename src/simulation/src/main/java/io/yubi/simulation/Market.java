package io.yubi.simulation;

import io.yubi.core.*;
import java.time.*;
import java.util.*;

/** Seeded synthetic observations. Hidden truth is constructed only in the evaluation module. */
public final class Market {
  private Market() {}

  public static final LocalDate START = LocalDate.of(2025, 1, 1);

  public record Data(List<Bond> bonds, List<Ledger.Fact> facts, long seed, boolean stress) {
    public Data {
      bonds = List.copyOf(bonds);
      facts = List.copyOf(facts);
    }
  }

  public static Data generate(long seed, int count, boolean stress) {
    Random rng = new Random(seed);
    List<Bond> bonds = new ArrayList<>();
    List<Ledger.Fact> facts = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      int rating = 1 + rng.nextInt(8);
      String sector = new String[] {"FINANCE", "INFRA", "INDUSTRIAL"}[i % 3];
      Bond b =
          new Bond(
              "B" + String.format(Locale.ROOT, "%05d", i),
              "ISS" + (i / 3),
              rating,
              sector,
              i % 2 == 0,
              100 + rng.nextDouble() * 900,
              START.minusYears(2),
              START.plusMonths(12 + rng.nextInt(228)),
              0.04 + rng.nextDouble() * 0.07,
              2,
              DayCount.Convention.US_30_360,
              false);
      bonds.add(b);
      for (int day = 0; day <= 181; day++) {
        if (i % 19 == 0) continue;
        double prob = (i % 5 == 0 ? 0.005 : 0.035);
        if (stress && day > 155) prob *= 0.2;
        boolean labelDay = day == 31 || day == 61 || day == 91 || day == 121 || day == 151;
        if (rng.nextDouble() < (labelDay ? 0.8 : prob)) {
          double spread =
              latent(seed, b, day, stress) + (0.0005 + rating * 0.00012) * rng.nextGaussian();
          Instant event = at(day);
          int late = rng.nextDouble() < 0.08 ? 4 : 0;
          var f =
              new Ledger.Fact(
                  "T" + i + "_" + day,
                  0,
                  b.id(),
                  Ledger.Kind.TRADE,
                  event,
                  event.plusSeconds(late * 86400L),
                  government(day, b, stress) + spread,
                  1 + rng.nextInt(50));
          facts.add(f);
          if (rng.nextDouble() < 0.03)
            facts.add(
                new Ledger.Fact(
                    f.id(),
                    1,
                    b.id(),
                    f.kind(),
                    event,
                    event.plusSeconds(7 * 86400L),
                    f.value() + 0.0002,
                    f.volume()));
        }
      }
      if (stress && i % 7 == 0)
        facts.add(
            new Ledger.Fact(
                "R" + i,
                0,
                b.id(),
                Ledger.Kind.RATING,
                at(160),
                at(161),
                Math.min(10, rating + 2),
                0));
    }
    for (int day : new int[] {30, 60, 90, 120, 150, 180})
      for (double term : new double[] {0.5, 1, 2, 3, 5, 7, 10, 20})
        facts.add(
            new Ledger.Fact(
                "C" + day + "_" + term,
                0,
                Double.toString(term),
                Ledger.Kind.CURVE,
                at(day),
                at(day),
                government(day, term, stress),
                0));
    return new Data(bonds, facts, seed, stress);
  }

  public static Instant at(int day) {
    return START.plusDays(day).atStartOfDay(ZoneOffset.UTC).toInstant();
  }

  /** Simulator mechanism; engine cannot import simulation. Evaluation uses this only as oracle. */
  public static double latent(long seed, Bond b, int day, boolean stress) {
    Random issuer = new Random(seed * 7919 + b.issuer().hashCode());
    double sector = b.sector().equals("INFRA") ? 0.004 : 0;
    return 0.002
        + b.rating() * 0.002
        + sector
        + issuer.nextDouble() * 0.004
        + 0.001 * Math.sin(day / 25.0 + b.rating())
        + (stress && day > 155 ? 0.012 + (b.rating() > 5 ? 0.015 : 0) : 0);
  }

  public static double government(int day, Bond b, boolean stress) {
    return government(
        day,
        java.time.temporal.ChronoUnit.DAYS.between(START.plusDays(day), b.maturity()) / 365.25,
        stress);
  }

  public static double government(int day, double years, boolean stress) {
    double x = years / 2, a = -Math.expm1(-x) / x;
    return 0.065
        + 0.001 * Math.sin(day / 60.0)
        - 0.012 * a
        + 0.008 * (a - Math.exp(-x))
        + (stress && day > 155 ? 0.008 : 0);
  }
}
