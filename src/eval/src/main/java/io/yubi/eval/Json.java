package io.yubi.eval;

import java.lang.reflect.*;
import java.util.*;

/** Canonical JSON: sorted object keys, JSON null for unavailable numeric values. */
public final class Json {
  private Json() {}

  public static String of(Object x) {
    if (x == null) return "null";
    if (x instanceof Number n) return Double.isFinite(n.doubleValue()) ? n.toString() : "null";
    if (x instanceof Boolean) return x.toString();
    if (x instanceof Map<?, ?> m) {
      List<String> items = new ArrayList<>();
      m.entrySet().stream()
          .sorted(Comparator.comparing(e -> e.getKey().toString()))
          .forEach(e -> items.add(of(e.getKey().toString()) + ":" + of(e.getValue())));
      return "{" + String.join(",", items) + "}";
    }
    if (x instanceof Iterable<?> list) {
      List<String> items = new ArrayList<>();
      for (Object v : list) items.add(of(v));
      return "[" + String.join(",", items) + "]";
    }
    if (x.getClass().isRecord()) {
      Map<String, Object> fields = new TreeMap<>();
      try {
        for (RecordComponent c : x.getClass().getRecordComponents())
          fields.put(c.getName(), c.getAccessor().invoke(x));
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      }
      return of(fields);
    }
    String s = x.toString();
    StringBuilder out = new StringBuilder("\"");
    for (char c : s.toCharArray())
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 32) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
          else out.append(c);
        }
      }
    return out.append('"').toString();
  }
}
