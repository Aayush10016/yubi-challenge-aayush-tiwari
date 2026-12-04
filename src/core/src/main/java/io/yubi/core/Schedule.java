package io.yubi.core;

import java.time.*;
import java.util.*;
import java.util.function.Predicate;

/** Backward anchored schedule. Short first stubs, optional EOM, explicit payment adjustment. */
public final class Schedule {
  private Schedule() {}

  public enum Adjustment {
    UNADJUSTED,
    FOLLOWING,
    MODIFIED_FOLLOWING
  }

  public record Period(
      LocalDate start, LocalDate end, LocalDate payment, LocalDate referenceStart) {}

  public static List<Period> periods(Bond b, Adjustment adjustment, Predicate<LocalDate> holiday) {
    if (java.time.temporal.ChronoUnit.MONTHS.between(b.issue(), b.maturity()) / (12 / b.frequency())
        > 10000) throw new IllegalArgumentException("SCHEDULE_TOO_LARGE");
    List<LocalDate> dates = new ArrayList<>();
    dates.add(b.maturity());
    for (int i = 1; ; i++) {
      LocalDate date = b.maturity().minusMonths((long) i * 12 / b.frequency());
      if (b.eom()) date = date.withDayOfMonth(date.lengthOfMonth());
      if (!date.isAfter(b.issue())) break;
      dates.add(date);
    }
    dates.add(b.issue());
    Collections.reverse(dates);
    List<Period> result = new ArrayList<>();
    for (int i = 1; i < dates.size(); i++) {
      LocalDate end = dates.get(i),
          ref = b.maturity().minusMonths((long) (dates.size() - i) * 12 / b.frequency());
      if (b.eom()) ref = ref.withDayOfMonth(ref.lengthOfMonth());
      result.add(new Period(dates.get(i - 1), end, adjust(end, adjustment, holiday), ref));
    }
    return List.copyOf(result);
  }

  public static LocalDate adjust(LocalDate d, Adjustment rule, Predicate<LocalDate> holiday) {
    if (rule == Adjustment.UNADJUSTED) return d;
    LocalDate next = d;
    int searched = 0;
    while (closed(next, holiday)) {
      next = next.plusDays(1);
      if (++searched > 366) throw new IllegalArgumentException("NO_BUSINESS_DAY_WITHIN_YEAR");
    }
    if (rule == Adjustment.MODIFIED_FOLLOWING && next.getMonth() != d.getMonth()) {
      next = d;
      searched = 0;
      while (closed(next, holiday)) {
        next = next.minusDays(1);
        if (++searched > 366) throw new IllegalArgumentException("NO_BUSINESS_DAY_WITHIN_YEAR");
      }
    }
    return next;
  }

  private static boolean closed(LocalDate d, Predicate<LocalDate> holiday) {
    return d.getDayOfWeek() == DayOfWeek.SATURDAY
        || d.getDayOfWeek() == DayOfWeek.SUNDAY
        || holiday.test(d);
  }
}
