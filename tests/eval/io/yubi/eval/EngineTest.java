package io.yubi.eval;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;
import io.yubi.core.*;
import io.yubi.engine.*;
import io.yubi.simulation.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;

class EngineTest {
  static Experiment.Fitted fitted;static Csv.Input input;
  @BeforeAll static void setup(){var m=Market.generate(42,180,false);input=new Csv.Input(m.bonds(),new Ledger(m.facts()));fitted=Experiment.fit(input);}
  @Test void intervalNestingPropagationAndReplay(){
    var s=fitted.state();int accepted=0;
    for(var r:fitted.test()){
      var p=new Valuator.Policy(.1,10,0,1e9,1e9);var a=Valuator.value(s,r,p);var b=Valuator.value(s,r,new Valuator.Policy(.05,10,0,1e9,1e9));
      if(a.status().equals("VALUED")&&b.status().equals("VALUED")){
        accepted++;assertTrue(a.lower()<=a.point()&&a.point()<=a.upper());assertTrue(b.lower()<=a.lower()&&b.upper()>=a.upper());
        var f=Pricer.flows(r.bond(),Market.START.plusDays(180));double benchmark=s.curve().yield(r.maturity());
        for(double spread:new double[]{a.spreadLower()-.001,a.spreadLower(),a.spread(),a.spreadUpper(),a.spreadUpper()+.001}){
          double price=Pricer.clean(f,benchmark+spread);assertEquals(spread>=a.spreadLower()&&spread<=a.spreadUpper(),price>=a.lower()&&price<=a.upper());
        }
        assertEquals(a,Certificate.issue(s,r,p).replay(s,input.bonds()));assertEquals(64,a.certificate().length());
        assertNotEquals(a.certificate(),b.certificate());
      }
    }
    assertTrue(accepted>50);
  }
  @Test void permutationThreadsAndAtomicSwaps() throws Exception {
    var engine=new Valuator(fitted.state());var policy=Valuator.Policy.defaults();var expected=engine.batch(fitted.test(),policy,1);
    List<Features.Row> shuffled=new ArrayList<>(fitted.test());Collections.shuffle(shuffled,new Random(42));assertEquals(expected,engine.batch(shuffled,policy,4));
    var s=fitted.state();var other=new Valuator.State(s.model(),s.difficulty(),s.calibration(),s.curve(),s.version()+"-B",s.mean(),s.sd(),s.precision(),s.oodThreshold(),s.drift(),s.availableFrom());var expectedB=new Valuator(other).batch(shuffled,policy,1);
    var pool=Executors.newFixedThreadPool(4);try{
      List<Future<?>> tasks=new ArrayList<>();for(int t=0;t<3;t++)tasks.add(pool.submit(()->{for(int i=0;i<50;i++){var actual=engine.batch(shuffled,policy,1);assertTrue(actual.equals(expected)||actual.equals(expectedB));}}));
      tasks.add(pool.submit(()->{for(int i=0;i<1000;i++)engine.replace(i%2==0?other:fitted.state());}));for(var f:tasks)f.get();
    }finally{pool.shutdownNow();}
  }
  @Test void futureFactsCannotChangeFeatures(){var r=fitted.test().get(0);var future=new Ledger.Fact("EVIL",0,r.bond().id(),Ledger.Kind.TRADE,Market.at(179),Market.at(190),1.0,5);var snapshot=input.ledger().append(future).asOf(Market.at(180));assertEquals(r,Features.of(r.bond(),input.bonds(),snapshot,fitted.state().curve()));}
  @Test void policyEvidenceMonotonicity(){
    for(var row:fitted.test()){var a=Valuator.value(fitted.state(),row,new Valuator.Policy(.1,20,3,180,8));var b=Valuator.value(fitted.state(),row,new Valuator.Policy(.1,10,1,365,16));if(a.status().equals("VALUED"))assertEquals("VALUED",b.status());}
    var state=fitted.state();var bond=input.bonds().get(0);var snapshot=input.ledger().asOf(Market.at(180));
    var before=Features.of(bond,input.bonds(),snapshot,state.curve());var fixedPolicy=new Valuator.Policy(.1,10,3,180,1e9);
    assertEquals("ABSTAIN",Valuator.value(state,before,fixedPolicy).status());
    var observation=new Ledger.Fact("CONTROLLED_NEW_EVIDENCE",0,bond.id(),Ledger.Kind.TRADE,Market.at(180),Market.at(180),state.curve().yield(before.maturity())+state.model().predict(before),10);
    var after=Features.of(bond,input.bonds(),input.ledger().append(observation).asOf(Market.at(180)),state.curve());
    assertEquals("VALUED",Valuator.value(state,after,fixedPolicy).status());
  }
  @Test void csvRoundTripAndTypedErrors() throws Exception {Path dir=Files.createTempDirectory("yubi-csv");try{var m=Market.generate(42,20,false);Csv.write(dir,m.bonds(),m.facts());var reloaded=Csv.read(dir);assertEquals(m.bonds(),reloaded.bonds());assertEquals(new Ledger(m.facts()).asOf(Market.at(180)),reloaded.ledger().asOf(Market.at(180)));Files.writeString(dir.resolve("bonds.csv"),"bad\n");assertThrows(Csv.InvalidInput.class,()->Csv.read(dir));}finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}}
  @Test void binomialBandOnExchangeableScoresFiveSeeds(){
    // Isolate the statistical invariant under its actual assumptions. Shifted market coverage is measured, not asserted as guaranteed.
    for(int seed=42;seed<47;seed++){
      Random rng=new Random(seed);double[] calibration=new double[1000];for(int i=0;i<calibration.length;i++)calibration[i]=Math.abs(rng.nextGaussian());Arrays.sort(calibration);
      double q=Uncertainty.Calibration.quantile(calibration,.1),hits=0;int n=2000;for(int i=0;i<n;i++)if(Math.abs(rng.nextGaussian())<=q)hits++;
      double p=hits/n,z=3.29,den=1+z*z/n,center=(p+z*z/(2*n))/den,half=z*Math.sqrt(p*(1-p)/n+z*z/(4.0*n*n))/den;
      // Calibration-set uncertainty also matters: use combined effective sample size.
      double extra=z*Math.sqrt(.9*.1/1000);assertTrue(.9>=center-half-extra&&.9<=center+half+extra);
    }
  }
  @Test void oracleCoverageMatchesAfterExactRepricing(){for(var m:Experiment.score(input,new TruthStore(42,false),42,false,fitted))assertEquals(m.coverage(),m.priceCoverage(),0);}
  @Test void demoFitTimeBound(){long t=System.nanoTime();Experiment.fit(input);assertTrue((System.nanoTime()-t)/1e9<60);}
  @Test void observedDriftForcesAbstentionAcrossFiveSeeds(){for(long seed=42;seed<47;seed++){var m=Market.generate(seed,180,true);var f=Experiment.fit(new Csv.Input(m.bonds(),new Ledger(m.facts())));assertTrue(f.state().drift(),"seed "+seed);for(var row:f.test()){var v=Valuator.value(f.state(),row,Valuator.Policy.defaults());assertEquals("ABSTAIN",v.status());assertTrue(v.reasons().contains("DRIFT_RECALIBRATION_REQUIRED"));assertTrue(Double.isNaN(v.point()));}}}
  @Test void fittedStatePermutationInvariance(){List<Models.Example> train=new ArrayList<>(fitted.training());Collections.shuffle(train,new Random(99));var other=Valuator.train(fitted.selected(),train,fitted.calibration(),fitted.state().curve());assertEquals(fitted.state().version(),other.version());for(var row:fitted.test())assertEquals(Valuator.value(fitted.state(),row,Valuator.Policy.defaults()),Valuator.value(other,row,Valuator.Policy.defaults()));}
}
