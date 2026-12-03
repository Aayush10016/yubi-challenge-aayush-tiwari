package io.yubi.eval;

import io.yubi.engine.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Offline report, no CDN or network requests; all content escaped before HTML insertion. */
public final class Report {
  private Report() {}

  public static void write(
      Path out,
      List<Experiment.Metric> metrics,
      List<Valuator.Result> valuations,
      Map<String, Object> benchmarks,
      Map<String, Double> timings,
      String selected,
      Map<String, Object> diagnostics)
      throws IOException {
    Files.createDirectories(out);
    Map<String, Object> data = new TreeMap<>();
    data.put("schemaVersion", 1);
    data.put("selectedModel", selected);
    data.put("metrics", metrics);
    data.put("valuations", valuations);
    data.put("diagnostics", diagnostics);
    Map<String, Double> ece = new TreeMap<>();
    for (boolean stress : new boolean[] {false, true})
      for (String model : List.of("last-trade", "median", "shrinkage", "ridge", "knn"))
        ece.put(
            model + (stress ? "-stress" : "-id"),
            metrics.stream()
                .filter(m -> m.model().equals(model) && m.stress() == stress)
                .mapToDouble(m -> Math.abs(m.coverage() - (1 - m.alpha())))
                .average()
                .orElse(Double.NaN));
    data.put("expectedCalibrationError", ece);
    Files.writeString(out.resolve("results.json"), Json.of(data) + "\n");
    Files.writeString(out.resolve("timings.json"), Json.of(timings) + "\n");
    Files.writeString(out.resolve("benchmarks.json"), Json.of(benchmarks) + "\n");
    StringBuilder h =
        new StringBuilder(
            """
      <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Yubi | Valuation evidence</title>
      <style>body{margin:0;background:#0a1220;color:#dce7f5;font:15px system-ui}main{max-width:1280px;margin:auto;padding:40px 24px}h1{font-size:40px;letter-spacing:-1.5px}h2{margin-top:36px}small,.muted{color:#a4b6cd}.tag{color:#6aedd0}section{background:#111e31;border:1px solid #263852;border-radius:14px;padding:20px;margin:20px 0;overflow:auto}table{border-collapse:collapse;width:100%;white-space:nowrap}td,th{padding:10px;border-bottom:1px solid #263852;text-align:left}th{color:#a4b6cd;font-size:12px}input{background:#0a1220;color:white;border:1px solid #52708c;padding:10px;border-radius:6px}svg{max-width:100%;height:auto}code{white-space:pre-wrap}button{background:#123b42;color:#6aedd0;border:1px solid #2e6c6a;padding:10px;border-radius:6px}</style>
      <main><div class="tag">YUBI ENGINEERING CAMPUS CHALLENGE · PROBLEM 2</div><h1>Price with evidence.</h1><p class="muted">Point-in-time valuation, calibrated uncertainty and explicit abstention.</p>
      <section><strong>Synthetic validation only.</strong> These are controlled experiments, not real-market performance. Conformal coverage needs exchangeability. Drift, dependent bonds, and selective abstention weaken that claim. SHA-256 certificates provide integrity, not authentication.</section>
      """);
    h.append("<p>Validation-selected default: <strong>")
        .append(esc(selected))
        .append(
            "</strong>. Timing measurements are stored separately from deterministic results.</p>");
    h.append("<section><h2>Reliability · in distribution / stress</h2>")
        .append(reliability(metrics))
        .append("</section>");
    h.append(
        "<section><h2>Model evidence · 90% intervals</h2><table><tr><th>Scenario</th><th>Model</th><th>Seeds</th><th>Spread MAE bp ± SD</th><th>Price MAE ± SD</th><th>Coverage</th><th>Width</th><th>Winkler</th><th>Abstention</th></tr>");
    for (boolean stress : new boolean[] {false, true})
      for (String model : List.of("last-trade", "median", "shrinkage", "ridge", "knn")) {
        var group =
            metrics.stream()
                .filter(m -> m.stress() == stress && m.model().equals(model) && m.alpha() == 0.1)
                .toList();
        if (group.isEmpty()) continue;
        h.append("<tr><td>")
            .append(stress ? "Stress" : "ID")
            .append("</td><td>")
            .append(model)
            .append("</td><td>")
            .append(group.size())
            .append("</td><td>")
            .append(stat(group.stream().mapToDouble(Experiment.Metric::spreadMaeBps).toArray()))
            .append("</td><td>")
            .append(stat(group.stream().mapToDouble(Experiment.Metric::priceMae).toArray()))
            .append("</td><td>")
            .append(
                fmt(group.stream().mapToDouble(Experiment.Metric::coverage).average().orElse(0)))
            .append("</td><td>")
            .append(fmt(group.stream().mapToDouble(Experiment.Metric::width).average().orElse(0)))
            .append("</td><td>")
            .append(fmt(group.stream().mapToDouble(Experiment.Metric::winkler).average().orElse(0)))
            .append("</td><td>")
            .append(
                fmt(group.stream().mapToDouble(Experiment.Metric::abstention).average().orElse(0)))
            .append("</td></tr>");
      }
    h.append(
        "</table></section><section><h2>Valuations · seed 42</h2><input aria-label='Filter bond or status' id='filter' placeholder='Filter bond or status'><table id='valuations'><tr><th>Bond</th><th>Status</th><th>Clean price</th><th>Price interval</th><th>Confidence score</th><th>Reasons</th><th>Certificate</th></tr>");
    for (var v : valuations)
      h.append("<tr><td>")
          .append(esc(v.id()))
          .append("</td><td>")
          .append(v.status())
          .append("</td><td>")
          .append(fmt(v.point()))
          .append("</td><td>")
          .append(fmt(v.lower()))
          .append(" – ")
          .append(fmt(v.upper()))
          .append("</td><td>")
          .append(fmt(v.confidence()))
          .append("</td><td>")
          .append(esc(String.join(", ", v.reasons())))
          .append("</td><td title='")
          .append(v.certificate())
          .append("'>")
          .append(v.certificate(), 0, 12)
          .append("…</td></tr>");
    h.append(
        "</table></section><section><h2>Conditional coverage</h2><table><tr><th>Seed</th><th>Scenario</th><th>Bucket</th><th>Coverage</th></tr>");
    for (var m : metrics)
      if (m.model().equals(selected) && m.alpha() == 0.1)
        for (var bucket : new TreeMap<>(m.buckets()).entrySet())
          h.append("<tr><td>")
              .append(m.seed())
              .append("</td><td>")
              .append(m.stress() ? "Stress" : "ID")
              .append("</td><td>")
              .append(esc(bucket.getKey()))
              .append("</td><td>")
              .append(fmt(bucket.getValue()))
              .append("</td></tr>");
    h.append("</table></section><section><h2>Coverage vs abstention · first ID seed</h2>")
        .append(
            scatter(
                diagnostics.get("coverageVsAbstention"),
                "abstention",
                "coverage",
                1,
                1,
                "Abstention rate",
                "Accepted coverage"))
        .append("</section><section><h2>Interval width vs staleness · accepted bonds</h2>")
        .append(
            scatter(
                diagnostics.get("widthVsStaleness"),
                "ageDays",
                "width",
                180,
                20,
                "Days since trade",
                "Price interval width"))
        .append("</section><section><h2>Measured latency & throughput</h2><code>")
        .append(esc(Json.of(benchmarks)))
        .append("</code></section><section><h2>Phase timings · seconds</h2><code>")
        .append(esc(Json.of(timings)))
        .append(
            "</code></section><p class='muted'>Aayush Tiwari · VIT · 23BCE11572</p></main><script>document.querySelector('#filter').addEventListener('input',e=>{for(const r of document.querySelectorAll('#valuations tr:not(:first-child)'))r.hidden=!r.textContent.toLowerCase().includes(e.target.value.toLowerCase())})</script></html>");
    Files.writeString(out.resolve("report.html"), h);
  }

  private static String scatter(
      Object data, String x, String y, double xmax, double ymax, String xlabel, String ylabel) {
    StringBuilder s =
        new StringBuilder("<svg viewBox='0 0 650 280' role='img' aria-label='")
            .append(xlabel)
            .append(" versus ")
            .append(ylabel)
            .append(
                "'><path d='M60 20 V240 H620' fill='none' stroke='#52708c'/><text x='240' y='270' fill='#a4b6cd'>")
            .append(xlabel)
            .append("</text><text x='65' y='18' fill='#a4b6cd'>")
            .append(ylabel)
            .append("</text>");
    if (data instanceof Iterable<?> list)
      for (Object o : list)
        if (o instanceof Map<?, ?> point
            && point.get(x) instanceof Number a
            && point.get(y) instanceof Number b)
          s.append("<circle cx='")
              .append(60 + Math.min(1, a.doubleValue() / xmax) * 560)
              .append("' cy='")
              .append(240 - Math.min(1, b.doubleValue() / ymax) * 210)
              .append("' r='4' fill='#6aedd0'><title>")
              .append(xlabel)
              .append(": ")
              .append(fmt(a.doubleValue()))
              .append("; ")
              .append(ylabel)
              .append(": ")
              .append(fmt(b.doubleValue()))
              .append("</title></circle>");
    return s.append("</svg>").toString();
  }

  private static String reliability(List<Experiment.Metric> metrics) {
    if (metrics.isEmpty())
      return "<p>Coverage unavailable: no evaluation truth was supplied for reviewer data.</p>";
    StringBuilder s =
        new StringBuilder(
            "<svg viewBox='0 0 650 300' role='img' aria-label='Nominal versus observed coverage'><path d='M60 20 V250 H620 M60 250 L620 20' fill='none' stroke='#52708c'/><text x='250' y='290' fill='#a4b6cd'>Nominal coverage: 80%, 90%, 95%</text><text x='65' y='18' fill='#a4b6cd'>Observed coverage</text>");
    for (boolean stress : new boolean[] {false, true}) {
      StringBuilder points = new StringBuilder();
      for (double alpha : new double[] {0.2, 0.1, 0.05}) {
        double coverage =
            metrics.stream()
                .filter(
                    m -> m.stress() == stress && m.model().equals("ridge") && m.alpha() == alpha)
                .mapToDouble(Experiment.Metric::coverage)
                .average()
                .orElse(0);
        double x = 60 + (1 - alpha) * 560, y = 250 - coverage * 230;
        points.append(x).append(',').append(y).append(' ');
        s.append("<circle cx='")
            .append(x)
            .append("' cy='")
            .append(y)
            .append("' r='5' fill='")
            .append(stress ? "#ffac80" : "#6aedd0")
            .append("'><title>Ridge ")
            .append(stress ? "stress" : "ID")
            .append(' ')
            .append(fmt(coverage))
            .append("</title></circle>");
      }
      s.append("<polyline points='")
          .append(points)
          .append("' fill='none' stroke='")
          .append(stress ? "#ffac80" : "#6aedd0")
          .append("'/>");
    }
    return s.append(
            "<text x='90' y='220' fill='#6aedd0'>Ridge: ID</text><text x='90' y='240' fill='#ffac80'>Ridge: stress</text></svg>")
        .toString();
  }

  private static String stat(double[] x) {
    double mean = Arrays.stream(x).average().orElse(0), sd = 0;
    for (double v : x) sd += (v - mean) * (v - mean);
    return fmt(mean) + " ± " + fmt(Math.sqrt(sd / Math.max(1, x.length - 1)));
  }

  private static String fmt(double x) {
    return Double.isFinite(x) ? String.format(Locale.ROOT, "%.4f", x) : "—";
  }

  private static String esc(String x) {
    return x.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }
}
