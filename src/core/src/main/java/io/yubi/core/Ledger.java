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
    /** Complete, length-prefixed observation material; clock order is not inferred. */
    public String canonical() {
      return Canonical.fields(
          "FACT-v2",
          id,
          revision,
          bondId,
          kind,
          eventTime,
          knowledgeTime,
          Double.toHexString(value),
          Double.toHexString(volume));
    }

    public Fact {
      if (id == null
          || id.isBlank()
          || bondId == null
          || bondId.isBlank()
          || kind == null
          || eventTime == null
          || knowledgeTime == null
          || revision < 0
          || !Double.isFinite(value)
          || !Double.isFinite(volume)
          || volume < 0) throw new IllegalArgumentException("INVALID_FACT");
      if (kind == Kind.RATING && (value < 1 || value > 10 || value != Math.rint(value)))
        throw new IllegalArgumentException("INVALID_RATING");
      if (kind == Kind.CURVE) {
        double tenor;
        try {
          tenor = Double.parseDouble(bondId);
        } catch (NumberFormatException bad) {
          throw new IllegalArgumentException("INVALID_CURVE_TENOR");
        }
        if (!Double.isFinite(tenor) || tenor <= 0)
          throw new IllegalArgumentException("INVALID_CURVE_TENOR");
      }
    }
  }

  public record Snapshot(Instant time, List<Fact> facts, String id) {
    public Snapshot {
      if (time == null || facts == null) throw new IllegalArgumentException("INVALID_SNAPSHOT");
      Map<String, Fact> ordered = new TreeMap<>();
      for (Fact f : facts) {
        if (f == null || f.eventTime().isAfter(time) || f.knowledgeTime().isAfter(time))
          throw new IllegalArgumentException("FUTURE_FACT_IN_SNAPSHOT");
        if (ordered.putIfAbsent(f.id(), f) != null)
          throw new IllegalArgumentException("DUPLICATE_SNAPSHOT_FACT");
      }
      facts = List.copyOf(ordered.values());
      StringBuilder material =
          new StringBuilder(Canonical.fields("SNAPSHOT-v2", time, facts.size()));
      for (Fact f : facts) material.append(Canonical.fields(f.canonical()));
      String expected = hash(material.toString());
      if (id != null && !id.equals(expected))
        throw new IllegalArgumentException("SNAPSHOT_INTEGRITY_MISMATCH");
      id = expected;
    }
  }

  private final List<Fact> facts;

  public Ledger(List<Fact> input) {
    Set<String> keys = new HashSet<>();
    for (Fact f : input)
      if (!keys.add(f.id() + ":" + f.revision()))
        throw new IllegalArgumentException("DUPLICATE_REVISION");
    Map<String, Fact> identity = new HashMap<>();
    for (Fact f : input) {
      Fact previous = identity.putIfAbsent(f.id(), f);
      if (previous != null
          && (!previous.bondId().equals(f.bondId()) || previous.kind() != f.kind()))
        throw new IllegalArgumentException("REVISION_IDENTITY_MISMATCH");
    }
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
    return new Snapshot(time, list, null);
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
