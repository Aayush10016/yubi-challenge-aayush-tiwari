package io.yubi.engine;

import io.yubi.core.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/** Strict unquoted UTF-8 CSV adapter with line-numbered typed validation failures. */
public final class Csv {
  private Csv() {}

  public static final class InvalidInput extends IllegalArgumentException {
    public InvalidInput(String message) {
      super(message);
    }
  }

  public record Input(List<Bond> bonds, Ledger ledger) {
    public Input {
      bonds = List.copyOf(bonds);
    }
  }

  private static List<String[]> rows(Path path, String header) throws IOException {
    List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
    if (lines.isEmpty() || !lines.get(0).equals(header))
      throw new InvalidInput(path.getFileName() + ":1 INVALID_HEADER expected " + header);
    List<String[]> out = new ArrayList<>();
    int n = header.split(",").length;
    for (int i = 1; i < lines.size(); i++) {
      String[] row = lines.get(i).split(",", -1);
      if (row.length != n
          || Arrays.stream(row).anyMatch(String::isBlank)
          || lines.get(i).contains("\""))
        throw new InvalidInput(
            path.getFileName() + ":" + (i + 1) + " INVALID_FIELDS (quoted CSV unsupported)");
      out.add(row);
    }
    return out;
  }

  public static Input read(Path dir) throws IOException {
    List<Bond> bonds = new ArrayList<>();
    List<Ledger.Fact> facts = new ArrayList<>();
    Set<String> ids = new HashSet<>();
    int line = 1;
    for (String[] r :
        rows(
            dir.resolve("bonds.csv"),
            "id,issuer,rating,sector,secured,size,issue,maturity,coupon,frequency,dayCount,eom")) {
      line++;
      try {
        if (!ids.add(r[0])
            || !List.of("true", "false").contains(r[4])
            || !List.of("true", "false").contains(r[11])) throw new IllegalArgumentException();
        bonds.add(
            new Bond(
                r[0],
                r[1],
                Integer.parseInt(r[2]),
                r[3],
                Boolean.parseBoolean(r[4]),
                Double.parseDouble(r[5]),
                LocalDate.parse(r[6]),
                LocalDate.parse(r[7]),
                Double.parseDouble(r[8]),
                Integer.parseInt(r[9]),
                DayCount.Convention.valueOf(r[10]),
                Boolean.parseBoolean(r[11])));
      } catch (RuntimeException e) {
        throw new InvalidInput("bonds.csv:" + line + " INVALID_BOND");
      }
    }
    for (String file : List.of("trades.csv", "ratings.csv", "curve.csv")) {
      line = 1;
      for (String[] r :
          rows(dir.resolve(file), "id,revision,bondId,kind,eventTime,knowledgeTime,value,volume")) {
        line++;
        try {
          Ledger.Kind kind = Ledger.Kind.valueOf(r[3]);
          if (kind != Ledger.Kind.CURVE && !ids.contains(r[2]))
            throw new IllegalArgumentException();
          if (file.equals("curve.csv") && kind != Ledger.Kind.CURVE
              || file.equals("ratings.csv") && kind != Ledger.Kind.RATING
              || file.equals("trades.csv")
                  && kind != Ledger.Kind.TRADE
                  && kind != Ledger.Kind.QUOTE) throw new IllegalArgumentException();
          double value = Double.parseDouble(r[6]);
          if (kind == Ledger.Kind.RATING && (value < 1 || value > 10 || value != Math.rint(value)))
            throw new IllegalArgumentException();
          if (kind == Ledger.Kind.CURVE
              && (!Double.isFinite(Double.parseDouble(r[2])) || !(Double.parseDouble(r[2]) > 0)))
            throw new IllegalArgumentException();
          facts.add(
              new Ledger.Fact(
                  r[0],
                  Integer.parseInt(r[1]),
                  r[2],
                  kind,
                  Instant.parse(r[4]),
                  Instant.parse(r[5]),
                  value,
                  Double.parseDouble(r[7])));
        } catch (RuntimeException e) {
          throw new InvalidInput(file + ":" + line + " INVALID_FACT");
        }
      }
    }
    if (bonds.isEmpty()) throw new InvalidInput("EMPTY_UNIVERSE");
    try {
      return new Input(bonds, new Ledger(facts));
    } catch (IllegalArgumentException e) {
      throw new InvalidInput(e.getMessage());
    }
  }

  public static void write(Path dir, List<Bond> bonds, List<Ledger.Fact> facts) throws IOException {
    Files.createDirectories(dir);
    StringBuilder b =
        new StringBuilder(
            "id,issuer,rating,sector,secured,size,issue,maturity,coupon,frequency,dayCount,eom\n");
    for (Bond x : bonds)
      b.append(
              String.join(
                  ",",
                  x.id(),
                  x.issuer(),
                  "" + x.rating(),
                  x.sector(),
                  "" + x.secured(),
                  "" + x.size(),
                  "" + x.issue(),
                  "" + x.maturity(),
                  "" + x.coupon(),
                  "" + x.frequency(),
                  "" + x.dayCount(),
                  "" + x.eom()))
          .append('\n');
    Files.writeString(dir.resolve("bonds.csv"), b);
    for (String file : List.of("trades.csv", "ratings.csv", "curve.csv")) {
      b = new StringBuilder("id,revision,bondId,kind,eventTime,knowledgeTime,value,volume\n");
      for (var f : facts) {
        boolean include =
            switch (file) {
              case "trades.csv" -> f.kind() == Ledger.Kind.TRADE || f.kind() == Ledger.Kind.QUOTE;
              case "ratings.csv" -> f.kind() == Ledger.Kind.RATING;
              default -> f.kind() == Ledger.Kind.CURVE;
            };
        if (include)
          b.append(
                  String.join(
                      ",",
                      f.id(),
                      "" + f.revision(),
                      f.bondId(),
                      "" + f.kind(),
                      "" + f.eventTime(),
                      "" + f.knowledgeTime(),
                      "" + f.value(),
                      "" + f.volume()))
              .append('\n');
      }
      Files.writeString(dir.resolve(file), b);
    }
  }
}
