package io.yubi.engine;

import io.yubi.core.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

/** Immutable versioned engine state; each batch captures one atomic state before work starts. */
public final class Valuator {
  public record Policy(double alpha,int minimumCalibration,int minimumPeers,double maxAge,double maxOod) {
    public Policy {if(!(alpha>0&&alpha<1)||minimumCalibration<1||minimumPeers<0||maxAge<0||maxOod<=0)throw new IllegalArgumentException("INVALID_POLICY");}
    public static Policy defaults(){return new Policy(0.1,20,3,180,8);}
  }
  public record State(Models.Model model,Uncertainty.Difficulty difficulty,Uncertainty.Calibration calibration,Curve curve,String version,double[] mean,double[] sd) {
    public State{mean=mean.clone();sd=sd.clone();}
    @Override public double[] mean(){return mean.clone();}@Override public double[] sd(){return sd.clone();}
    public double ood(Features.Row r){double[] x=r.vector();double sum=0;for(int i=1;i<x.length;i++)sum+=Math.pow((x[i]-mean[i])/sd[i],2);return Math.sqrt(sum/(x.length-1));}
  }
  public record Result(String id,String status,double point,double lower,double upper,double yield,double spread,double spreadLower,double spreadUpper,double confidence,List<String> reasons,String snapshot,String version,String certificate) {
    public Result{reasons=List.copyOf(reasons);}
    public String canonical(){return id+"|"+status+"|"+Double.toHexString(point)+"|"+Double.toHexString(lower)+"|"+Double.toHexString(upper)+"|"+Double.toHexString(yield)+"|"+Double.toHexString(spread)+"|"+Double.toHexString(spreadLower)+"|"+Double.toHexString(spreadUpper)+"|"+Double.toHexString(confidence)+"|"+reasons+"|"+snapshot+"|"+version;}
  }
  private final AtomicReference<State> state;
  public Valuator(State initial){state=new AtomicReference<>(initial);}
  public void replace(State next){state.set(Objects.requireNonNull(next));}
  public State state(){return state.get();}
  public static State train(String model,List<Models.Example> train,List<Models.Example> cal,Curve curve) {
    Models.Model m=Models.fit(model,train);Uncertainty.Difficulty d=Uncertainty.difficulty(model,train);int p=train.get(0).row().vector().length;double[] mean=new double[p],sd=new double[p];
    for(var e:train){double[] x=e.row().vector();for(int i=0;i<p;i++)mean[i]+=x[i]/train.size();}
    for(var e:train){double[] x=e.row().vector();for(int i=0;i<p;i++)sd[i]+=Math.pow(x[i]-mean[i],2)/train.size();}
    for(int i=0;i<p;i++)sd[i]=Math.max(0.01,Math.sqrt(sd[i]));
    String version=Ledger.hash(model+"|"+train.stream().map(e->e.row().snapshot().id()+e.row().bond().id()+Double.toHexString(e.spread())).toList()+"|"+cal.stream().map(e->e.row().snapshot().id()+e.row().bond().id()+Double.toHexString(e.spread())).toList()+"|"+curve);
    return new State(m,d,new Uncertainty.Calibration(m,d,cal),curve,version,mean,sd);
  }
  public Result value(Features.Row row,Policy policy){return value(state.get(),row,policy);}
  public static Result value(State s,Features.Row r,Policy p) {
    List<String> reasons=new ArrayList<>();int n=s.calibration.count(r.bucket());
    if(r.age()>p.maxAge())reasons.add("STALE_QUOTE");
    if(r.comparables()<p.minimumPeers())reasons.add("FEW_COMPARABLES");
    if(s.ood(r)>p.maxOod())reasons.add("OUT_OF_DISTRIBUTION");
    if(n<p.minimumCalibration())reasons.add("SMALL_CALIBRATION_BUCKET");
    double q=s.calibration.quantile(r.bucket(),p.alpha(),p.minimumCalibration());
    if(!Double.isFinite(q))reasons.add("INSUFFICIENT_CALIBRATION");
    double spread=s.model.predict(r),w=q*s.difficulty.sigma(r),benchmark=s.curve.yield(r.maturity()),yield=benchmark+spread;
    Pricer.Flows f=Pricer.flows(r.bond(),r.snapshot().time().atZone(ZoneOffset.UTC).toLocalDate());
    double point=Double.NaN,lo=Double.NaN,hi=Double.NaN,confidence=0;
    if(reasons.isEmpty() && yield-w>-r.bond().frequency()) {
      point=Pricer.clean(f,yield);lo=Pricer.clean(f,yield+w);hi=Pricer.clean(f,yield-w);
      confidence=Math.max(0,Math.min(1,(1-Math.exp(-n/30.0))*Math.exp(-(hi-lo)/Math.max(1,Math.abs(point)))));
    } else if(reasons.isEmpty())reasons.add("YIELD_OUTSIDE_DOMAIN");
    String status=reasons.isEmpty()?"VALUED":"ABSTAIN";
    if(!reasons.isEmpty()){spread=Double.NaN;yield=Double.NaN;w=Double.NaN;}
    Result raw=new Result(r.bond().id(),status,point,lo,hi,yield,spread,spread-w,spread+w,confidence,reasons,r.snapshot().id(),s.version,"");
    String cert=Ledger.hash(r.bond()+"|"+r.snapshot().id()+"|"+Arrays.toString(r.vector())+"|"+p+"|"+raw.canonical());
    return new Result(raw.id,raw.status,point,lo,hi,yield,spread,spread-w,spread+w,confidence,reasons,raw.snapshot,raw.version,cert);
  }
  public List<Result> batch(List<Features.Row> rows,Policy p,int threads) {
    if(threads<1)throw new IllegalArgumentException("INVALID_THREADS");State captured=state.get();
    var sorted=rows.stream().sorted(Comparator.comparing(r->r.bond().id())).toList();
    if(threads==1)return sorted.stream().map(r->value(captured,r,p)).toList();
    ForkJoinPool pool=new ForkJoinPool(threads);
    try{return pool.submit(()->IntStream.range(0,sorted.size()).parallel().mapToObj(i->value(captured,sorted.get(i),p)).toList()).get();}
    catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}catch(ExecutionException e){throw new IllegalStateException(e.getCause());}finally{pool.shutdown();}
  }
}
