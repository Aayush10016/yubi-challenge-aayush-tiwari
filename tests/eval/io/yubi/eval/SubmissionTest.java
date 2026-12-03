package io.yubi.eval;

import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SubmissionTest {
  @Test void exactSectionsHeaderAndWordBudget() throws Exception {
    Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.exists(root.resolve("SUBMISSION.md")))root=root.getParent();assertNotNull(root);
    String text=Files.readString(root.resolve("SUBMISSION.md"));assertTrue(text.strip().split("\\s+").length<=800,"SUBMISSION exceeds 800 words");
    for(String field:new String[]{"Problem:","Candidate Name:","Institution & Roll:","GitHub Repository Link:","Target Commit Hash:"})assertTrue(text.contains(field),field);
    String[] titles={"Problem Definition","Solution Approach with usecase","User Interface Design","System Architecture & Technical Approach","Invariants/Concurrency/Edge Conditions","Empirical Benchmarks","Trade-offs & 10x Scalability","AI Assistance Audit Log"};
    for(int i=0;i<titles.length;i++)assertTrue(text.contains("## "+(i+1)+". "+titles[i]),titles[i]);assertEquals(8,text.lines().filter(x->x.startsWith("## ")).count());
  }
}
