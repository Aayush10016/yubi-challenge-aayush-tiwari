package io.yubi.engine;

import io.yubi.core.*;
import java.util.*;

/** Replay envelope. Retain the source universe and rebuild the identified immutable model state. */
public record Certificate(
    Bond contract,
    Ledger.Snapshot snapshot,
    Valuator.Policy policy,
    String modelVersion,
    Valuator.Result output) {
  /** Capture the actual contract, visible facts, complete policy and resulting integrity digest. */
  public static Certificate issue(Valuator.State state, Features.Row row, Valuator.Policy policy) {
    return new Certificate(
        row.bond(), row.snapshot(), policy, state.version(), Valuator.value(state, row, policy));
  }

  /**
   * Rebuild features rather than trusting stored feature values; reject inconsistent input
   * material.
   */
  public Valuator.Result replay(Valuator.State state, List<Bond> universe) {
    if (!state.version().equals(modelVersion))
      throw new IllegalArgumentException("MODEL_VERSION_MISMATCH");
    Bond restored =
        universe.stream()
            .filter(b -> b.id().equals(contract.id()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("MISSING_REPLAY_CONTRACT"));
    if (!restored.equals(contract)) throw new IllegalArgumentException("REPLAY_CONTRACT_MISMATCH");
    Ledger.Snapshot restoredSnapshot = new Ledger(snapshot.facts()).asOf(snapshot.time());
    if (!restoredSnapshot.id().equals(snapshot.id()))
      throw new IllegalArgumentException("SNAPSHOT_INTEGRITY_MISMATCH");
    Valuator.Result result =
        Valuator.value(
            state, Features.of(restored, universe, restoredSnapshot, state.curve()), policy);
    if (!result.equals(output)) throw new IllegalArgumentException("REPLAY_OUTPUT_MISMATCH");
    return result;
  }
}
