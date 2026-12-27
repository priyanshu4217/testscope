package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import testscope.Recording.TestRecord;

class SelectionTest {
    private final Map<String, String> files = new HashMap<>(Map.of("pom.xml", "1"));
    private final Map<String, String> classes = new HashMap<>(Map.of(
            "Pay", "1", "Login", "1", "Job", "1", "Unused", "1", "PayTest", "1", "LoginTest", "1", "ScanTest", "1", "BadTest", "1"));
    private final Recording recording = new Recording("java 21", "now", true, Map.copyOf(files), Map.copyOf(classes), Map.of(), Set.of("Job"), Map.of(
            "PayTest", new TestRecord(false, false, Set.of("PayTest", "Pay")),
            "LoginTest", new TestRecord(false, false, Set.of("LoginTest", "Login")),
            "ScanTest", new TestRecord(false, true, Set.of("ScanTest")),
            "BadTest", new TestRecord(true, false, Set.of("BadTest"))));

    @Test
    void withNoChangeOnlyTheFailedTestRuns() {
        assertEquals(List.of("LoginTest", "PayTest", "ScanTest"), select().skipped());
    }

    @Test
    void aChangedClassSelectsTheTestsThatUsedIt() {
        classes.put("Pay", "2");
        assertEquals(List.of("LoginTest"), select().skipped()); // ScanTest runs on any class change
        assertEquals(List.of("Pay"), select().decisions().get("PayTest").changedUsed());
    }

    @Test
    void aDeletedClassSelectsTheTestsThatUsedIt() {
        classes.remove("Pay");
        assertEquals(List.of("LoginTest"), select().skipped());
    }

    @Test
    void anUnusedOrNewClassOnlySelectsTestsThatSearchTheClasspath() {
        classes.put("Unused", "2");
        classes.put("BrandNew", "1");
        assertEquals(List.of("LoginTest", "PayTest"), select().skipped());
    }

    @Test
    void aDeletedTestIsNotListed() {
        classes.remove("PayTest");
        assertFalse(select().decisions().containsKey("PayTest"));
    }

    @Test
    void everythingRunsWhenTheRecordingMayNotApply() {
        files.put("pom.xml", "2");
        assertRunsEverything(select());
        files.put("pom.xml", "1");

        files.put("src/main/resources/app.properties", "1");
        assertRunsEverything(select());
        files.remove("src/main/resources/app.properties");

        classes.put("Job", "2"); // used by a process that no test is known to have started
        assertRunsEverything(select());
        classes.put("Job", "1");

        classes.put("module-info", "1");
        assertRunsEverything(select());
        classes.remove("module-info");

        assertRunsEverything(Selection.decide(recording, "java 25", new Snapshot(files, classes, Map.of(), Map.of())));
    }

    private Selection select() {
        return Selection.decide(recording, "java 21", new Snapshot(files, classes, Map.of(), Map.of()));
    }

    private static void assertRunsEverything(Selection selection) {
        assertFalse(selection.runEverything().isEmpty());
        assertTrue(selection.skipped().isEmpty());
    }
}
