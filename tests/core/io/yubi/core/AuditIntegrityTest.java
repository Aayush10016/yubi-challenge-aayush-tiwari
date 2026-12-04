package io.yubi.core;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class AuditIntegrityTest {
  @Test void snapshotsRejectFutureFactsAndForgedIdentifiers(){
    Instant now=Instant.parse("2025-01-01T00:00:00Z");
    var future=new Ledger.Fact("X",0,"B",Ledger.Kind.TRADE,now.plusSeconds(1),now,.08,1);
    assertThrows(IllegalArgumentException.class,()->new Ledger.Snapshot(now,List.of(future),null));
    var visible=new Ledger.Fact("X",0,"B",Ledger.Kind.TRADE,now,now,.08,1);
    assertThrows(IllegalArgumentException.class,()->new Ledger.Snapshot(now,List.of(visible),"forged"));
    var other=new Ledger.Fact("Y",0,"B",Ledger.Kind.TRADE,now,now,.09,1);
    assertEquals(new Ledger(List.of(visible,other)).asOf(now),new Ledger.Snapshot(now,List.of(other,visible),null));
  }
  @Test void correctionsCannotSilentlyChangeLogicalIdentity(){
    Instant now=Instant.EPOCH;var a=new Ledger.Fact("X",0,"B1",Ledger.Kind.TRADE,now,now,.08,1);
    var b=new Ledger.Fact("X",1,"B2",Ledger.Kind.TRADE,now,now,.08,1);
    assertThrows(IllegalArgumentException.class,()->new Ledger(List.of(a,b)));
  }
  @Test void canonicalContractEncodingCannotConfuseFieldDelimiters(){
    var a=bond("x, issuer=y","z");var b=bond("x","y, issuer=z");
    assertEquals(a.toString(),b.toString());
    assertNotEquals(a.canonical(),b.canonical());
    assertNotEquals(Canonical.fields("a","bc"),Canonical.fields("ab","c"));
    assertNotEquals(Canonical.fields((Object)null),Canonical.fields("null"));
  }
  static Bond bond(String id,String issuer){return new Bond(id,issuer,2,"FINANCE",true,100,LocalDate.of(2020,1,1),LocalDate.of(2030,1,1),.05,2,DayCount.Convention.US_30_360,false);}
  @Test void bothReferencesHaveIndependentDailyEnumeration(){
    for(int year:new int[]{2016,2017}){
      LocalDate settlement=LocalDate.of(2008,2,15),maturity=LocalDate.of(year,11,15);
      int payments=0;double dirty=0;
      for(LocalDate d=settlement.plusDays(1);!d.isAfter(maturity);d=d.plusDays(1))if(d.getDayOfMonth()==15&&(d.getMonthValue()==5||d.getMonthValue()==11)){
        dirty+=(2.875+(d.equals(maturity)?100:0))/Math.pow(1.0325,.5+payments);payments++;
      }
      var contract=new Bond("REF","I",2,"FINANCE",true,100,LocalDate.of(2000,11,15),maturity,.0575,2,DayCount.Convention.US_30_360,false);
      var flows=Pricer.flows(contract,settlement);
      assertEquals(year==2017?20:18,payments);assertEquals(payments,flows.amounts().length);
      assertEquals(dirty-1.4375,Pricer.clean(flows,.065),1e-11);
      assertEquals(dirty-1.4375,Pricer.reference(flows,.065).doubleValue(),1e-11);
    }
  }
  @Test void accrualStaysInsideCouponAcrossConventionsAndLeapBoundaries(){
    for(var dc:DayCount.Convention.values())for(int f:new int[]{1,2,4})for(int month=1;month<=12;month++){
      var b=new Bond("EOM","I",2,"FINANCE",true,100,LocalDate.of(2020,1,1),LocalDate.of(2030,8,31),.06,f,dc,true);
      LocalDate settlement=YearMonth.of(2024,month).atEndOfMonth();var flows=Pricer.flows(b,settlement);
      assertTrue(flows.accrued()>=0);assertTrue(flows.accrued()<=100*.06/f+1e-12);
      assertEquals(.04,Pricer.yield(flows,Pricer.clean(flows,.04)),1e-10);
    }
  }
}
