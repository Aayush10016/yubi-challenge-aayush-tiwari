package io.yubi.core;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

/** Append-only bitemporal facts. Revisions supersede only when both clocks are visible. */
public final class Ledger {
  public enum Kind {
    TRADE,
    QUOTE,
    RATING,
    CURVE
  }

  public record Fact(
      String id,
      int revision,
      String bondId,
      Kind kind,
      Instant eventTime,
      Instant knowledgeTime,
      double value,
      double volume) {
    public Fact {
      if (id == null
          || bondId == null
          || kind == null
          || eventTime == null
          || knowledgeTime == null
          || revision < 0
          || !Double.isFinite(value)
          || !Double.isFinite(volume)
          || volume < 0) throw new IllegalArgumentException("INVALID_FACT");
    }
  }

  public record Snapshot(Instant time, List<Fact> facts, String id) {
    public Snapshot {
      facts = List.copyOf(facts);
    }
  }

  private final List<Fact> facts;

  public Ledger(List<Fact> input) {
    Set<String> keys = new HashSet<>();
    for (Fact f : input)
      if (!keys.add(f.id() + ":" + f.revision()))
        throw new IllegalArgumentException("DUPLICATE_REVISION");
    facts = List.copyOf(input);
  }

  public Ledger append(Fact f) {
    List<Fact> copy = new ArrayList<>(facts);
    copy.add(f);
    return new Ledger(copy);
  }

  public Snapshot asOf(Instant time) {
    Map<String, Fact> active = new TreeMap<>();
    for (Fact f : facts)
      if (!f.eventTime().isAfter(time) && !f.knowledgeTime().isAfter(time))
        active.merge(f.id(), f, (a, b) -> a.revision() > b.revision() ? a : b);
    List<Fact> list = List.copyOf(active.values());
    return new Snapshot(time, list, hash(time + "|" + list));
  }

  public static String hash(String input) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
