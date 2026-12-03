package io.yubi.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import net.jqwik.api.*;
import java.time.*;
import java.util.*;

class PricerTest {
  static Bond bond(LocalDate maturity,double coupon,int frequency){return new Bond("X","ISS",3,"INFRA",true,100,LocalDate.of(2000,11,15),maturity,coupon,frequency,DayCount.Convention.US_30_360,false);}
  @Test void microsoftReferencesAndIndependentDailyCounter() {
    LocalDate settlement=LocalDate.of(2008,2,15);
    var r1=Pricer.flows(bond(LocalDate.of(2017,11,15),0.0575,2),settlement);
    assertEquals(20,r1.amounts().length);assertEquals(1.4375,r1.accrued(),1e-14);
    assertEquals(94.63436162,Pricer.clean(r1,0.065),5e-9);
    var r2=Pricer.flows(bond(LocalDate.of(2016,11,15),0.0575,2),settlement);
    assertEquals(95.04287440,Pricer.clean(r2,0.065),5e-9);
    assertEquals(0.065,Pricer.yield(r2,95.04287),1e-6);
    // Independent enumeration walks dates, never calls schedule generation.
    double sum=0;int count=0;
    for(LocalDate d=settlement.plusDays(1);!d.isAfter(LocalDate.of(2017,11,15));d=d.plusDays(1))if(d.getDayOfMonth()==15&&(d.getMonthValue()==5||d.getMonthValue()==11)) {
      sum+=(2.875+(d.equals(LocalDate.of(2017,11,15))?100:0))/Math.pow(1.0325,0.5+count);count++;
    }
    assertEquals(20,count);assertEquals(sum-1.4375,Pricer.clean(r1,0.065),1e-12);
  }
  @Test void tenThousandParityMonotonicityAndRoundTrips() {
    Random rng=new Random(42);
    for(int i=0;i<10000;i++) {
      var b=bond(LocalDate.of(2010+rng.nextInt(35),11,15),rng.nextDouble()*0.12,new int[]{1,2,4}[i%3]);
      var f=Pricer.flows(b,LocalDate.of(2008,2,15));double y=-0.03+rng.nextDouble()*0.3;
      double p=Pricer.clean(f,y);
      assertEquals(p,Pricer.reference(f,y).doubleValue(),2e-9);
      assertTrue(p>Pricer.clean(f,y+0.0001));
      assertEquals(y,Pricer.yield(f,p),1e-10);
      assertEquals(Pricer.dirty(f,y)-f.accrued(),p,1e-13);
    }
  }
  @Test void zeroCouponAndCouponDate() {
    var f=Pricer.flows(bond(LocalDate.of(2010,11,15),0,2),LocalDate.of(2008,11,15));
    assertEquals(100/Math.pow(1.05,4),Pricer.clean(f,0.1),1e-12);assertEquals(0,f.accrued());
    assertThrows(IllegalArgumentException.class,()->Pricer.clean(f,Double.NaN));
    assertThrows(IllegalArgumentException.class,()->Pricer.clean(f,1e300));
    assertThrows(IllegalArgumentException.class,()->Pricer.yield(f,1e300));
    var par=Pricer.flows(bond(LocalDate.of(2010,11,15),0.06,2),LocalDate.of(2008,11,15));assertEquals(100,Pricer.clean(par,0.06),1e-10);
  }
  @Test void februaryEomAndAdjustments() {
    var dc=DayCount.Convention.US_30_360;assertEquals(30.0/360,dc.fraction(LocalDate.of(2024,2,29),LocalDate.of(2024,3,31),null,null,2),1e-14);
    assertEquals(LocalDate.of(2024,8,30),Schedule.adjust(LocalDate.of(2024,8,31),Schedule.Adjustment.MODIFIED_FOLLOWING,d->false));
    assertEquals(1,DayCount.Convention.ACT_ACT_ISDA.fraction(LocalDate.of(2024,1,1),LocalDate.of(2025,1,1),null,null,2),1e-14);
    assertThrows(IllegalArgumentException.class,()->Schedule.adjust(LocalDate.of(2024,1,1),Schedule.Adjustment.FOLLOWING,d->true));
  }
  @Test void stubEomAndAllConventions() {
    for(var dc:DayCount.Convention.values()) {
      Bond b=new Bond("EOM","ISS",2,"X",true,100,LocalDate.of(2023,10,10),LocalDate.of(2026,8,31),.06,2,dc,true);
      var schedule=Schedule.periods(b,Schedule.Adjustment.UNADJUSTED,d->false);
      for(var p:schedule)assertEquals(p.end().lengthOfMonth(),p.end().getDayOfMonth());
      var f=Pricer.flows(b,LocalDate.of(2024,8,31));assertEquals(100,Pricer.clean(f,.06),1e-10);
      var stub=Pricer.flows(b,LocalDate.of(2023,10,10));assertTrue(stub.amounts()[0]<3);
      var near=Pricer.flows(b,b.maturity().minusDays(1));assertEquals(100,Pricer.clean(near,.06),.002);
    }
  }
  @Test void bitemporalAndPermutationIsolation() {
    Instant t=Instant.parse("2025-01-01T00:00:00Z");
    var f=new Ledger.Fact("X",0,"B",Ledger.Kind.TRADE,t,t,0.1,1);var ledger=new Ledger(List.of(f));
    var correction=new Ledger.Fact("X",1,"B",Ledger.Kind.TRADE,t,t.plusSeconds(100),0.2,1);
    assertEquals(ledger.asOf(t),ledger.append(correction).asOf(t));assertEquals(0.2,ledger.append(correction).asOf(t.plusSeconds(100)).facts().get(0).value());
    var future=new Ledger.Fact("Y",0,"B",Ledger.Kind.TRADE,t.plusSeconds(10),t,0.5,1);assertEquals(ledger.asOf(t),ledger.append(future).asOf(t));
    assertThrows(UnsupportedOperationException.class,()->ledger.asOf(t).facts().clear());
  }
}
