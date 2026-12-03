package io.yubi.cli;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The actual five-seed batch, report and benchmark path must terminate and replay deterministically. */
class PipelineTest {
  @TempDir Path directory;
  @Test void fullDemoTerminatesAndReplaysWithinBudget() throws Exception {
    long started=System.nanoTime();Path first=directory.resolve("first"),second=directory.resolve("second");
    Main.main(new String[]{"evaluate","--out",first.toString()});
    Main.main(new String[]{"evaluate","--out",second.toString()});
    assertTrue((System.nanoTime()-started)/1e9<60,"two demo runs exceeded generous 60-second test budget");
    assertArrayEquals(Files.readAllBytes(first.resolve("results.json")),Files.readAllBytes(second.resolve("results.json")));
    String data=Files.readString(first.resolve("results.json"));
    for(int seed=42;seed<=46;seed++)assertTrue(data.contains("\"seed\":"+seed));
    assertTrue(data.contains("\"stress\":true"));assertTrue(data.contains("\"stress\":false"));
    String html=Files.readString(first.resolve("report.html"));
    assertTrue(html.contains("Coverage vs abstention"));assertTrue(html.contains("aria-label"));
    assertTrue(Files.exists(first.resolve("benchmarks.json")));assertTrue(Files.exists(first.resolve("timings.json")));
    Path review=directory.resolve("review");
    Main.main(new String[]{"valuate","--input",first.resolve("sample").toString(),"--out",review.toString()});
    assertTrue(Files.readString(review.resolve("report.html")).contains("Coverage unavailable"));
  }
}
