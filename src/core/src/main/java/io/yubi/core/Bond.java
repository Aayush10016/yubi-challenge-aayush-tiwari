package io.yubi.core;

import java.time.LocalDate;

/** Fixed rate bullet bond; rates are decimal, prices per 100 face. */
public record Bond(
    String id,
    String issuer,
    int rating,
    String sector,
    boolean secured,
    double size,
    LocalDate issue,
    LocalDate maturity,
    double coupon,
    int frequency,
    DayCount dayCount,
    boolean eom) {
  public Bond {
    if (id == null
        || id.isBlank()
        || issuer == null
        || sector == null
        || dayCount == null
        || issue == null
        || maturity == null
        || !maturity.isAfter(issue)
        || rating < 1
        || rating > 10
        || !Double.isFinite(coupon)
        || coupon < 0
        || !Double.isFinite(size)
        || size <= 0
        || (frequency != 1 && frequency != 2 && frequency != 4))
      throw new IllegalArgumentException("INVALID_BOND");
  }
}
