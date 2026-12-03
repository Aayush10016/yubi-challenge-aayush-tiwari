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

  @PostMapping("/valuations")
  public Valuator.Result value(@RequestBody Request request) {
    if (request == null || request.id() == null || request.id().isBlank())
      throw new IllegalArgumentException("MISSING_BOND_ID");
    var r = rows.get(request.id());
    if (r == null) throw new IllegalArgumentException("UNKNOWN_BOND");
    var v = engine.value(r, policy(request));
    results.put(v.id(), v);
    return v;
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
        : ResponseEntity.ok(
            Map.of(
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
                rows.get(id).bond(),
                "valuationTime",
                rows.get(id).snapshot().time(),
                "integrityOnly",
                true));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
    return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
  }
}
