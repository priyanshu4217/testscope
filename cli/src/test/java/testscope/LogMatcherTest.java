package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class LogMatcherTest {
    @Test
    void givesEachTestItsOwnLog() {
        var logs = List.of(log("ATest", "Shop"), log("BTest", "Bank"));
        assertEquals("[ATest, Shop]", used("ATest", logs, "ATest", "BTest"));
        assertEquals("[BTest, Bank]", used("BTest", logs, "ATest", "BTest"));
    }

    @Test
    void aTestDoesNotInheritClassesFromItsSubclass() {
        var logs = List.of(log("BaseTest", "Shop"), log("BaseTest", "ChildTest", "Shop", "Bank"));
        assertEquals("[BaseTest, Shop]", used("BaseTest", logs, "BaseTest", "ChildTest"));
        assertEquals("[Bank, BaseTest, ChildTest, Shop]", used("ChildTest", logs, "BaseTest", "ChildTest"));
    }

    @Test
    void aSuiteDoesNotSpreadItsClassesToEveryTest() {
        var logs = List.of(log("AllTests", "ATest", "BTest", "Shop", "Bank"), log("ATest", "Shop"), log("BTest", "Bank"));
        assertEquals("[ATest, Shop]", used("ATest", logs, "AllTests", "ATest", "BTest"));
        assertEquals("[ATest, AllTests, BTest, Bank, Shop]", used("AllTests", logs, "AllTests", "ATest", "BTest"));
    }

    @Test
    void testsThatLoadEachOtherShareBothLogs() {
        var logs = List.of(log("ATest", "BTest", "Shop"), log("ATest", "BTest", "Bank"));
        assertEquals("[ATest, BTest, Bank, Shop]", used("ATest", logs, "ATest", "BTest"));
    }

    @Test
    void combinesLogsWhenATestRanTwice() {
        var logs = List.of(log("ATest", "Shop"), log("ATest", "Bank"));
        assertEquals("[ATest, Bank, Shop]", used("ATest", logs, "ATest"));
    }

    @Test
    void doesNotNarrowWhenTheCountsOnlyMatchByAccident() {
        // ATest ran twice while BTest and CTest shared a JVM: three logs, three tests.
        var logs = List.of(log("ATest", "Shop"), log("ATest", "Bank"), log("BTest", "CTest", "Login"));
        assertEquals("[ATest, Bank, Shop]", used("ATest", logs, "ATest", "BTest", "CTest"));
    }

    @Test
    void oneSharedJvmMeansEveryTestUsesEverything() {
        var logs = List.of(log("ATest", "BTest", "Shop", "Bank"));
        assertEquals("[ATest, BTest, Bank, Shop]", used("ATest", logs, "ATest", "BTest"));
    }

    @Test
    void leavesOutTestsWithoutALog() {
        assertEquals(Set.of("ATest"), LogMatcher.match(Set.of("ATest", "BTest"), List.of(log("ATest"))).keySet());
    }

    @Test
    void aChildProcessBelongsToEveryTestRunningWhenItStarted() {
        var early = running(100, 110, "EarlyTest");
        var both = List.of(running(105, 130, "SlowTest"), running(120, 130, "LateTest"));
        var matched = LogMatcher.match(Set.of("EarlyTest", "SlowTest", "LateTest"), List.of(early, both.get(0), both.get(1)));

        assertEquals(Set.of(), LogMatcher.addChildProcesses(matched, List.of(running(108, 109, "Job"))));
        assertEquals(2, matched.get("EarlyTest").size());
        assertEquals(2, matched.get("SlowTest").size());
        assertEquals(1, matched.get("LateTest").size());
    }

    @Test
    void aProcessNoTestCanHaveStartedIsReported() {
        var matched = LogMatcher.match(Set.of("ATest"), List.of(running(100, 110, "ATest")));
        assertEquals(Set.of("Job"), LogMatcher.addChildProcesses(matched, List.of(running(500, 501, "Job"))));
    }

    private static JvmLog log(String... classes) {
        return running(0, 0, classes);
    }

    private static JvmLog running(long started, long ended, String... classes) {
        return new JvmLog(JvmLog.Kind.TEST, Set.of(classes), false, started, ended);
    }

    private static String used(String test, List<JvmLog> logs, String... tests) {
        Set<String> all = new TreeSet<>();
        LogMatcher.match(Set.of(tests), logs).get(test).forEach(l -> all.addAll(l.projectClasses()));
        return all.toString();
    }
}
