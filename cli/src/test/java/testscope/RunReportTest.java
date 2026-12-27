package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import testscope.RunLog.Choice;
import testscope.TestResults.Result;

class RunReportTest {
    private final RunLog log = new RunLog();
    private final TestResults results = new TestResults(Map.of(
            "shop.PayTest", new Result(true, 1.5), "shop.LoginTest", new Result(true, 0.5), "shop.NewTest", new Result(false, 0.1)), false);

    RunReportTest() {
        log.tests.put("shop.PayTest", new Choice(true, "uses Pay, which changed", List.of("shop.PayTest", "shop.Pay")));
        log.tests.put("shop.LoginTest", new Choice(false, "none of the classes it uses changed", List.of()));
    }

    @Test
    void aFailureThatWouldHaveBeenSkippedIsAMiss() {
        RunReport report = new RunReport(log, results, true, 90);
        assertEquals(List.of("shop.LoginTest", "shop.PayTest"), report.failed());
        assertEquals(List.of("shop.LoginTest"), report.missed());
        assertEquals("Shadow mode: ran all 3 test classes. TestScope would have run 2.", report.summary());
    }

    @Test
    void anUnknownTestCountsAsSelected() {
        assertEquals("not in the recording", new RunReport(log, results, false, 1).rows.get("shop.NewTest").reason());
    }

    @Test
    void whenEverythingRunsNothingCanBeMissed() {
        RunLog all = new RunLog();
        all.runEverything.add("pom.xml changed");
        RunReport report = new RunReport(all, results, true, 1);
        assertEquals(List.of(), report.missed());
        assertTrue(report.summary().contains("because pom.xml changed"));
    }

    @Test
    void savesBothReports(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve(".testscope"));
        new RunReport(log, results, true, 90).save(dir);
        String json = Files.readString(dir.resolve(".testscope/report.json")), md = Files.readString(dir.resolve(".testscope/report.md"));
        assertTrue(json.contains("\"name\":\"shop.PayTest\",\"selected\":true,\"reason\":\"uses Pay, which changed\",\"path\":[\"shop.PayTest\",\"shop.Pay\"],\"outcome\":\"FAILED\",\"seconds\":1.500"), json);
        assertTrue(md.contains("Would have been missed:** `shop.LoginTest`") && md.contains("1 min 30 s"), md);
    }

    @Test
    void escapesJson() {
        assertEquals("{\"a\":[\"\\\"\\\\\\u000a\",1,true,0.500]}", Json.write(Map.of("a", List.of("\"\\\n", 1, true, 0.5))));
    }
}
