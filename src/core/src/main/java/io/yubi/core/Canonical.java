package io.yubi.core;

/**
 * Length-prefixed, domain-tagged fields for unambiguous integrity hashes. Null is distinct from
 * text.
 */
public final class Canonical {
  private Canonical() {}

  public static String fields(Object... values) {
    StringBuilder out = new StringBuilder();
    for (Object value : values) {
      if (value == null) out.append("-1:");
      else {
        String text = value.toString();
        out.append(text.length()).append(':').append(text);
      }
    }
    return out.toString();
  }
}
