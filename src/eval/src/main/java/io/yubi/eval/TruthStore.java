package io.yubi.eval;

import io.yubi.core.Bond;
import io.yubi.simulation.Market;

/** Oracle only for scoring. The engine has no Maven dependency on this module. */
public record TruthStore(long seed, boolean stress) {
  public double spread(Bond b, int day) {
    return Market.latent(seed, b, day, stress);
  }
}
