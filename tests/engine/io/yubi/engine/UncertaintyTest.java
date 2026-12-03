package io.yubi.engine;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class UncertaintyTest {
  @Test void nonfinitePolicyRejected(){assertThrows(IllegalArgumentException.class,()->new Valuator.Policy(.1,20,3,Double.NaN,8));assertThrows(IllegalArgumentException.class,()->new Valuator.Policy(.1,20,3,180,Double.NaN));assertEquals(-Models.transform(.1),Models.transform(-.1),1e-12);assertTrue(Double.isFinite(Models.transform(-1e100)));}
  @Test void truthIsolation(){noClasses().that().resideInAPackage("io.yubi.engine..").should().dependOnClassesThat().resideInAnyPackage("io.yubi.eval..","io.yubi.simulation..").check(new ClassFileImporter().importPackages("io.yubi.engine"));}
  @Test void finiteSampleRankAndNesting(){double[] s={1,2,3,4,5,6,7,8,9};assertEquals(9,Uncertainty.Calibration.quantile(s,0.1));assertTrue(Double.isInfinite(Uncertainty.Calibration.quantile(s,0.05)));assertTrue(Uncertainty.Calibration.quantile(s,0.2)<=Uncertainty.Calibration.quantile(s,0.1));}
  @Test void driftMonitor(){var a=new Uncertainty.Adaptive(0.1,0.1,0,false);for(int i=0;i<12;i++)a=a.update(true);assertTrue(a.drift());assertTrue(a.alpha()<0.1);}
}
