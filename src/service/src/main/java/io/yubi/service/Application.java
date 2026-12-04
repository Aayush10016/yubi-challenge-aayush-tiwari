package io.yubi.service;

import io.yubi.engine.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

/** Thin HTTP adapter over the pure engine. Load reviewer CSV with --yubi.input=directory. */
@SpringBootApplication
@RestController
public class Application {
  private final Valuator engine;
  private final Map<String, Features.Row> rows;
  private final ConcurrentMap<String, Valuator.Result> results = new ConcurrentHashMap<>();
  private final Map<String, Map<String, Object>> certificatesBySha =
      Collections.synchronizedMap(
          new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Map<String, Object>> eldest) {
              return size() > 4096;
            }
          });

  public Application(org.springframework.core.env.Environment environment)
      throws java.io.IOException {
    String directory = environment.getProperty("yubi.input", "out/sample");
    var fitted =
        Trainer.fit(
            Csv.read(Path.of(directory)),
            java.time.Instant.parse(environment.getProperty("yubi.asof", "2025-06-30T00:00:00Z")));
    engine = new Valuator(fitted.state());
    Map<String, Features.Row> map = new TreeMap<>();
    for (var r : fitted.test()) map.put(r.bond().id(), r);
    rows = Map.copyOf(map);
  }

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }

  public record Request(
      String id, Double alpha, Integer nMin, Integer minimumPeers, Double maxAge, Double maxOod) {}

  private Valuator.Policy policy(Request r) {
    var d = Valuator.Policy.defaults();
    return new Valuator.Policy(
        r.alpha() == null ? d.alpha() : r.alpha(),
        r.nMin() == null ? d.minimumCalibration() : r.nMin(),
        r.minimumPeers() == null ? d.minimumPeers() : r.minimumPeers(),
        r.maxAge() == null ? d.maxAge() : r.maxAge(),
        r.maxOod() == null ? d.maxOod() : r.maxOod());
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("status", "UP", "modelVersion", engine.state().version(), "bonds", rows.size());
  }

  @GetMapping("/bonds")
  public List<Map<String, Object>> bonds() {
    var defaults = Valuator.Policy.defaults();
    List<Map<String, Object>> list = new ArrayList<>(rows.size());
    for (var r : rows.values()) {
      var b = r.bond();
      var v = engine.value(r, defaults);
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("id", b.id());
      item.put("issuer", b.issuer());
      item.put("rating", r.rating());
      item.put("sector", b.sector());
      item.put("secured", b.secured());
      item.put("size", b.size());
      item.put("issue", b.issue());
      item.put("maturity", b.maturity());
      item.put("coupon", b.coupon());
      item.put("frequency", b.frequency());
      item.put("dayCount", b.dayCount().code());
      item.put("eom", b.eom());
      item.put("yearsToMaturity", r.maturity());
      item.put("ageDays", r.age());
      item.put("hasObservedTrade", r.age() < 99999);
      item.put("bucket", r.bucket());
      item.put("calibrationCount", engine.state().calibration().count(r.bucket()));
      item.put("oodScore", engine.state().ood(r));
      item.put("comparables", r.comparables());
      item.put("count30", r.count30());
      item.put("count90", r.count90());
      item.put("volume30", r.volume30());
      item.put("volume90", r.volume90());
      item.put("lastSpread", r.lastSpread());
      item.put("comparableMedian", r.comparableMedian());
      item.put("issuerMedian", r.issuerMedian());
      item.put("quoteSpread", r.quoteSpread());
      item.put("valuationTime", r.snapshot().time());
      item.put("defaultStatus", v.status());
      item.put("defaultPoint", v.point());
      item.put("defaultLower", v.lower());
      item.put("defaultUpper", v.upper());
      item.put("defaultYield", v.yield());
      item.put("defaultSpread", v.spread());
      item.put(
          "spreadSource",
          v.status().equals("VALUED") ? "MODEL" : (r.age() < 99999 ? "OBSERVED" : "IMPUTED_PEER"));
      item.put("defaultConfidence", v.confidence());
      item.put("defaultReasons", v.reasons());
      list.add(item);
    }
    return list;
  }

  @PostMapping("/valuations")
  public Valuator.Result value(@RequestBody Request request) {
    if (request == null || request.id() == null || request.id().isBlank())
      throw new IllegalArgumentException("MISSING_BOND_ID");
    var r = rows.get(request.id());
    if (r == null) throw new IllegalArgumentException("UNKNOWN_BOND");
    var v = engine.value(r, policy(request));
    results.put(v.id(), v);
    certificatesBySha.put(v.certificate(), certificateBody(v, r));
    return v;
  }

  private Map<String, Object> certificateBody(Valuator.Result v, Features.Row r) {
    return Map.of(
        "sha256",
        v.certificate(),
        "canonicalOutput",
        v.canonical(),
        "snapshot",
        v.snapshot(),
        "modelVersion",
        v.version(),
        "policy",
        v.policy(),
        "contract",
        r.bond(),
        "valuationTime",
        r.snapshot().time(),
        "integrityOnly",
        true);
  }

  @PostMapping("/what-if")
  public Valuator.Result whatIf(@RequestBody Request request) {
    return value(request);
  }

  @GetMapping("/valuations/{id}")
  public ResponseEntity<Valuator.Result> get(@PathVariable("id") String id) {
    var v = results.get(id);
    return v == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(v);
  }

  @GetMapping("/certificates/{id}")
  public ResponseEntity<Map<String, Object>> certificate(@PathVariable("id") String id) {
    var v = results.get(id);
    return v == null
        ? ResponseEntity.notFound().build()
        : ResponseEntity.ok(certificateBody(v, rows.get(id)));
  }

  @GetMapping("/certificates/hash/{sha}")
  public ResponseEntity<Map<String, Object>> certificateByHash(@PathVariable("sha") String sha) {
    var cert = certificatesBySha.get(sha);
    return cert == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(cert);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
    return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
  }
}
