package io.yubi.core;
import net.jqwik.api.*;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
class SchedulePropertyTest {
  @Property(tries=100,seed="42") void increasingSchedule(@ForAll @net.jqwik.api.constraints.IntRange(min=1,max=40) int years) {
    var b=PricerTest.bond(LocalDate.of(2008+years,11,15),0.05,2);var p=Schedule.periods(b,Schedule.Adjustment.UNADJUSTED,d->false);
    for(var x:p){assertTrue(x.end().isAfter(x.start()));assertEquals(x.end(),x.payment());}
    assertEquals(b.maturity(),p.get(p.size()-1).end());
  }
}
