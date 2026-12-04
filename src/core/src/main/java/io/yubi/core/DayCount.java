package io.yubi.core;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Year fraction; ICMA requires a reference coupon period. Dates are unadjusted. */
public interface DayCount {
  /** Stable contract identifier; custom implementations must supply their own immutable code. */
  default String code() {
    if (this instanceof Enum<?> e) return e.name();
    throw new IllegalArgumentException("DAY_COUNT_CODE_REQUIRED");
  }

  double fraction(
      LocalDate a, LocalDate b, LocalDate referenceStart, LocalDate referenceEnd, int frequency);

  enum Convention implements DayCount {
    US_30_360,
    EURO_30_360,
    ACT_360,
    ACT_365F,
    ACT_ACT_ISDA,
    ACT_ACT_ICMA;

    public double fraction(LocalDate a, LocalDate b, LocalDate rs, LocalDate re, int f) {
      if (b.isBefore(a)) return -fraction(b, a, rs, re, f);
      long days = ChronoUnit.DAYS.between(a, b);
      return switch (this) {
        case ACT_360 -> days / 360.0;
        case ACT_365F -> days / 365.0;
        case ACT_ACT_ICMA -> {
          if (!re.isAfter(rs) || f <= 0)
            throw new IllegalArgumentException("INVALID_REFERENCE_PERIOD");
          yield days / (double) ChronoUnit.DAYS.between(rs, re) / f;
        }
        case ACT_ACT_ISDA -> {
          double sum = 0;
          LocalDate cursor = a;
          while (cursor.isBefore(b)) {
            LocalDate end = LocalDate.of(cursor.getYear() + 1, 1, 1);
            if (end.isAfter(b)) end = b;
            sum += ChronoUnit.DAYS.between(cursor, end) / (cursor.isLeapYear() ? 366.0 : 365.0);
            cursor = end;
          }
          yield sum;
        }
        case EURO_30_360, US_30_360 -> {
          int d1 = a.getDayOfMonth(), d2 = b.getDayOfMonth();
          if (this == EURO_30_360) {
            d1 = Math.min(30, d1);
            d2 = Math.min(30, d2);
          } else {
            boolean feb1 = a.getMonthValue() == 2 && d1 == a.lengthOfMonth();
            boolean feb2 = b.getMonthValue() == 2 && d2 == b.lengthOfMonth();
            if (feb1 && feb2) d2 = 30;
            if (feb1 || d1 == 31) d1 = 30;
            if (d2 == 31 && d1 >= 30) d2 = 30;
          }
          yield ((b.getYear() - a.getYear()) * 360
                  + (b.getMonthValue() - a.getMonthValue()) * 30
                  + d2
                  - d1)
              / 360.0;
        }
      };
    }
  }
}
