package io.yubi.core;

import java.math.*;
import java.time.LocalDate;
import java.util.*;

/** Periodic yield discounting, unadjusted accrual dates, settlement ex coupon on coupon date. */
public final class Pricer {
  private Pricer() {}

  public record Flows(double[] amounts, double[] periods, double accrued, int frequency) {
    public Flows {
      amounts = amounts.clone();
      periods = periods.clone();
      if (amounts.length != periods.length
          || amounts.length == 0
          || frequency <= 0
          || !Double.isFinite(accrued)) throw new IllegalArgumentException("INVALID_FLOWS");
      for (int i = 0; i < amounts.length; i++)
        if (!Double.isFinite(amounts[i])
            || amounts[i] < 0
            || !Double.isFinite(periods[i])
            || periods[i] <= 0
            || (i > 0 && periods[i] <= periods[i - 1]))
          throw new IllegalArgumentException("INVALID_FLOWS");
    }

    @Override
    public double[] amounts() {
      return amounts.clone();
    }

    @Override
    public double[] periods() {
      return periods.clone();
    }
  }

  public record Risk(double macaulay, double modified, double convexity, double dv01) {}

  public static Flows flows(Bond b, LocalDate settlement) {
    if (settlement.isBefore(b.issue()) || !settlement.isBefore(b.maturity()))
      throw new IllegalArgumentException("INVALID_SETTLEMENT");
    List<Double> cash = new ArrayList<>(), times = new ArrayList<>();
    double accrued = 0, t = 0;
    boolean first = true;
    for (Schedule.Period p : Schedule.periods(b, Schedule.Adjustment.UNADJUSTED, d -> false)) {
      if (!p.end().isAfter(settlement)) continue;
      double ref =
          b.dayCount()
              .fraction(p.referenceStart(), p.end(), p.referenceStart(), p.end(), b.frequency());
      double full =
          b.dayCount().fraction(p.start(), p.end(), p.referenceStart(), p.end(), b.frequency())
              / ref
              / b.frequency();
      if (first) {
        accrued =
            100
                * b.coupon()
                * b.dayCount()
                    .fraction(p.start(), settlement, p.referenceStart(), p.end(), b.frequency())
                / ref
                / b.frequency();
        t =
            b.dayCount().fraction(settlement, p.end(), p.referenceStart(), p.end(), b.frequency())
                / ref;
        // 30/360 can collapse Aug 30 -> Aug 31 to zero. Preserve positive economic time.
        if (t == 0 && settlement.isBefore(p.end())) {
          t =
              java.time.temporal.ChronoUnit.DAYS.between(settlement, p.end())
                  / (double)
                      java.time.temporal.ChronoUnit.DAYS.between(p.referenceStart(), p.end());
          accrued = 100 * b.coupon() * (full - t / b.frequency());
        }
        first = false;
      } else t += 1;
      cash.add(100 * b.coupon() * full + (p.end().equals(b.maturity()) ? 100 : 0));
      times.add(t);
    }
    return new Flows(
        cash.stream().mapToDouble(x -> x).toArray(),
        times.stream().mapToDouble(x -> x).toArray(),
        accrued,
        b.frequency());
  }

  public static double dirty(Flows f, double yield) {
    if (!Double.isFinite(yield) || yield <= -f.frequency())
      throw new IllegalArgumentException("INVALID_YIELD");
    double base = 1 + yield / f.frequency(), sum = 0;
    for (int i = 0; i < f.amounts.length; i++) sum += f.amounts[i] * Math.pow(base, -f.periods[i]);
    if (!Double.isFinite(sum)) throw new IllegalArgumentException("PRICE_OVERFLOW");
    if (sum <= 0) throw new IllegalArgumentException("PRICE_UNDERFLOW");
    return sum;
  }

  public static double clean(Flows f, double yield) {
    return dirty(f, yield) - f.accrued();
  }

  public static double yield(Flows f, double price) {
    if (!Double.isFinite(price) || price + f.accrued() <= 0)
      throw new IllegalArgumentException("INVALID_PRICE");
    double lo = -f.frequency() + 1e-9, hi = 1;
    try {
      if (clean(f, lo) < price) throw new IllegalArgumentException("YIELD_OUTSIDE_BRACKET");
    } catch (IllegalArgumentException range) {
      if (!"PRICE_OVERFLOW".equals(range.getMessage())) throw range;
    }
    while (clean(f, hi) > price && hi < 1e12) hi *= 2;
    if (clean(f, hi) > price) throw new IllegalArgumentException("YIELD_OUTSIDE_BRACKET");
    double x = 0.05;
    for (int i = 0; i < 180; i++) {
      double value = clean(f, x) - price;
      if (value > 0) lo = x;
      else hi = x;
      double derivative = 0, base = 1 + x / f.frequency();
      for (int j = 0; j < f.amounts.length; j++)
        derivative -=
            f.amounts[j] * f.periods[j] / f.frequency() * Math.pow(base, -f.periods[j] - 1);
      double next = x - value / derivative;
      if (!Double.isFinite(next) || next <= lo || next >= hi) next = (lo + hi) / 2;
      if (Math.abs(next - x) < 1e-13) return next;
      x = next;
    }
    throw new IllegalStateException("YIELD_NOT_CONVERGED");
  }

  public static Risk risk(Flows f, double y) {
    double price = dirty(f, y), d = 0, c = 0, base = 1 + y / f.frequency();
    for (int i = 0; i < f.amounts.length; i++) {
      double pv = f.amounts[i] * Math.pow(base, -f.periods[i]);
      d += pv * f.periods[i] / f.frequency();
      c += pv * f.periods[i] * (f.periods[i] + 1) / (f.frequency() * f.frequency() * base * base);
    }
    return new Risk(d / price, d / price / base, c / price, price * d / price / base * 1e-4);
  }

  /** DECIMAL128 reference, fractional powers via decimal log/exp Taylor series (no double pow). */
  public static BigDecimal reference(Flows f, double y) {
    MathContext mc = MathContext.DECIMAL128;
    BigDecimal base =
        BigDecimal.ONE.add(BigDecimal.valueOf(y).divide(BigDecimal.valueOf(f.frequency()), mc), mc);
    if (base.signum() <= 0) throw new IllegalArgumentException("INVALID_YIELD");
    BigDecimal log = log(base), sum = BigDecimal.ZERO, discount = BigDecimal.ONE;
    for (int i = 0; i < f.amounts.length; i++) {
      if (i > 0 && Math.abs(f.periods[i] - f.periods[i - 1] - 1) < 1e-12)
        discount = discount.divide(base, mc);
      else discount = exp(log.multiply(BigDecimal.valueOf(-f.periods[i]), mc));
      sum = sum.add(BigDecimal.valueOf(f.amounts[i]).multiply(discount, mc), mc);
    }
    return sum.subtract(BigDecimal.valueOf(f.accrued()), mc);
  }

  private static BigDecimal log(BigDecimal x) {
    MathContext m = MathContext.DECIMAL128;
    int n = 0;
    while (x.compareTo(new BigDecimal("1.1")) > 0 || x.compareTo(new BigDecimal("0.9")) < 0) {
      x = x.sqrt(m);
      n++;
    }
    BigDecimal z = x.subtract(BigDecimal.ONE).divide(x.add(BigDecimal.ONE), m),
        z2 = z.multiply(z, m),
        term = z,
        sum = z;
    for (int k = 3; k < 1001; k += 2) {
      term = term.multiply(z2, m);
      BigDecimal add = term.divide(BigDecimal.valueOf(k), m);
      sum = sum.add(add, m);
      if (add.abs().compareTo(new BigDecimal("1e-36")) < 0) break;
    }
    return sum.multiply(BigDecimal.valueOf(2).pow(n + 1), m);
  }

  private static BigDecimal exp(BigDecimal x) {
    MathContext m = MathContext.DECIMAL128;
    int n = 0;
    while (x.abs().compareTo(new BigDecimal("0.1")) > 0) {
      x = x.divide(BigDecimal.valueOf(2), m);
      n++;
    }
    BigDecimal sum = BigDecimal.ONE, t = BigDecimal.ONE;
    for (int i = 1; i < 300; i++) {
      t = t.multiply(x, m).divide(BigDecimal.valueOf(i), m);
      sum = sum.add(t, m);
      if (t.abs().compareTo(new BigDecimal("1e-36")) < 0) break;
    }
    for (int i = 0; i < n; i++) sum = sum.multiply(sum, m);
    return sum;
  }
}
