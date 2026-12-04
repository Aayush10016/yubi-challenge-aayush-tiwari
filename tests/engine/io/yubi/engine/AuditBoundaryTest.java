package io.yubi.engine;

import static org.junit.jupiter.api.Assertions.*;
import io.yubi.core.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class AuditBoundaryTest {
  static final Instant NOW=Instant.parse("2025-06-30T00:00:00Z");
  static Bond bond(String id,int rating,String sector){return new Bond(id,"ISS"+id,rating,sector,true,100,LocalDate.of(2020,1,1),LocalDate.of(2030,1,1),.05,2,DayCount.Convention.US_30_360,false);}
  static Ledger.Fact trade(String id,String bond,Instant time,double yield){return new Ledger.Fact(id,0,bond,Ledger.Kind.TRADE,time,time,yield,10);}
  static void addCurve(List<Ledger.Fact> facts,String prefix,Instant time,double rate){for(double tenor:new double[]{1,2,5,10})facts.add(new Ledger.Fact(prefix+tenor,0,""+tenor,Ledger.Kind.CURVE,time,time,rate,0));}
  @Test void comparableRatingsUseVisibleMigrations(){
    var target=bond("TARGET",2,"FINANCE");List<Bond> universe=new ArrayList<>(List.of(target));List<Ledger.Fact> facts=new ArrayList<>();
    for(int i=0;i<3;i++){var peer=bond("P"+i,8,"FINANCE");universe.add(peer);facts.add(trade("T"+i,peer.id(),NOW.minusSeconds(86400),.07));facts.add(new Ledger.Fact("R"+i,0,peer.id(),Ledger.Kind.RATING,NOW.minusSeconds(172800),NOW.minusSeconds(86400),2,0));}
    var ledger=new Ledger(facts);var row=Features.of(target,universe,ledger.asOf(NOW),new Curve(.05,0,0,2));
    assertEquals(3,row.comparables());assertEquals(.02,row.comparableMedian(),1e-12);
    var future=new Ledger.Fact("FUTURE",0,"P0",Ledger.Kind.RATING,NOW.minusSeconds(1),NOW.plusSeconds(1),9,0);
    assertEquals(row,Features.of(target,universe,ledger.append(future).asOf(NOW),new Curve(.05,0,0,2)));
  }
  @Test void driftIsPrequentialEvenForTheLastTradeBaseline(){
    List<Bond> bonds=new ArrayList<>();List<Ledger.Fact> facts=new ArrayList<>();
    addCurve(facts,"C",NOW.minusSeconds(60*86400L),.05);
    for(int i=0;i<12;i++){var b=bond("B"+i,2,"FINANCE");bonds.add(b);facts.add(trade("OLD"+i,b.id(),NOW.minusSeconds(50*86400L),.06));facts.add(trade("JUMP"+i,b.id(),NOW.minusSeconds(2*86400L),.20));}
    var input=new Csv.Input(bonds,new Ledger(facts));Instant frame=NOW.minusSeconds(40*86400L);var context=Features.context(bonds,input.ledger().asOf(frame),new Curve(.05,0,0,2));
    List<Models.Example> train=new ArrayList<>();for(int repeat=0;repeat<2;repeat++)for(Bond b:bonds)train.add(new Models.Example(context.row(b),.01,frame.plusSeconds(86400)));
    var state=Valuator.train("last-trade",train,train,new Curve(.05,0,0,2));
    var diagnostic=Trainer.assessDrift(state,input,NOW);assertEquals(12,diagnostic.observations());assertTrue(diagnostic.misses()>0);assertTrue(diagnostic.drift());
    List<Ledger.Fact> changed=new ArrayList<>(facts);addCurve(changed,"LATER",NOW.minusSeconds(86400),.15);
    assertEquals(diagnostic,Trainer.assessDrift(state,new Csv.Input(bonds,new Ledger(changed)),NOW));
  }
  @Test void futureLabelsCannotValueAnEarlierSnapshotOrEnterEarlierResidualFolds(){
    var b=bond("B",2,"FINANCE");var snap=new Ledger(List.of(trade("T","B",NOW.minusSeconds(86400),.06))).asOf(NOW);
    var row=Features.of(b,List.of(b),snap,new Curve(.05,0,0,2));List<Models.Example> examples=new ArrayList<>();
    for(int i=0;i<20;i++)examples.add(new Models.Example(row,.01,NOW.plusSeconds(86400)));
    var state=Valuator.train("ridge",examples,examples,new Curve(.05,0,0,2));
    var error=assertThrows(IllegalArgumentException.class,()->Valuator.value(state,row,Valuator.Policy.defaults()));assertEquals("MODEL_NOT_AVAILABLE_AS_OF",error.getMessage());
    assertArrayEquals(new double[]{Math.log(.005),0,0,0},Uncertainty.difficulty("ridge",examples).coefficients());
  }
  @Test void futureCurveCannotEnterHistoricalFeaturesOrValuations(){
    var b=bond("B",2,"FINANCE");var snap=new Ledger(List.of()).asOf(NOW);var curve=new Curve(.05,0,0,2).asOf(NOW.plusSeconds(1));
    assertThrows(IllegalArgumentException.class,()->Features.of(b,List.of(b),snap,curve));
    var r=row(b,snap);List<Models.Example> examples=new ArrayList<>();for(int i=0;i<20;i++)examples.add(new Models.Example(r,.01));
    var state=Valuator.train("ridge",examples,examples,curve);
    var error=assertThrows(IllegalArgumentException.class,()->Valuator.value(state,r,Valuator.Policy.defaults()));assertEquals("CURVE_NOT_AVAILABLE_AS_OF",error.getMessage());
  }
  @Test void numericalAndLabelErrorsAreTyped(){
    assertThrows(IllegalArgumentException.class,()->Models.solve(new double[][]{{Double.NaN}},new double[]{1},.1));
    assertThrows(IllegalArgumentException.class,()->Models.solve(new double[][]{{1e308}},new double[]{1},.1));
    assertThrows(IllegalArgumentException.class,()->new Curve(Double.NaN,0,0,2));
    assertThrows(IllegalArgumentException.class,()->new Curve(.05,0,0,2).yield(-1));
    assertThrows(IllegalArgumentException.class,()->new Ledger.Fact("C",0,"Infinity",Ledger.Kind.CURVE,NOW,NOW,.05,0));
  }
  @Test void hierarchicalGroupsCannotCollideWhenRatingDigitsMeetSectorNames(){
    List<Models.Example> a=new ArrayList<>(),b=new ArrayList<>();var snap=new Ledger(List.of()).asOf(NOW);
    for(int i=0;i<24;i++)for(int group=0;group<2;group++){
      int rating=group==0?1:10;String sector=group==0?"0TECH":"TECH",renamed=group==0?"0TECH":"OTHER";double label=group==0?.005:.1;
      a.add(new Models.Example(row(bond("A"+group+i,rating,sector),snap),label));b.add(new Models.Example(row(bond("A"+group+i,rating,renamed),snap),label));
    }
    var query=row(bond("NEW",1,"0TECH"),snap);
    assertEquals(Models.fit("shrinkage",a).predict(query),Models.fit("shrinkage",b).predict(query),1e-12);
  }
  static Features.Row row(Bond b,Ledger.Snapshot snapshot){return new Features.Row(b,snapshot,5,b.rating(),.02,5,2,3,20,30,.02,5,.02,.02);}
}
