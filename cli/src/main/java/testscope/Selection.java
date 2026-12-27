package testscope;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import testscope.Recording.TestRecord;

/**
 * Which recorded tests must run, and why.
 *
 * @param runEverything reasons to ignore the recording and run the full suite; empty if there are none
 * @param changes       every class that differs from the recording
 * @param decisions     one per recorded test class that still exists
 */
record Selection(List<String> runEverything, Map<String, Change> changes, Map<String, Decision> decisions) {

    enum Change { CHANGED, ADDED, DELETED }

    /**
     * @param reason      why the test runs regardless of which classes it used, or null
     * @param changedUsed the changed classes that this test used
     */
    record Decision(String reason, List<String> changedUsed) {
        boolean run() {
            return reason != null || !changedUsed.isEmpty();
        }
    }

    static Selection decide(Recording then, String environment, Snapshot now) {
        List<String> everything = new ArrayList<>();
        if (!then.environment().equals(environment)) {
            everything.add("environment changed from [" + then.environment() + "] to [" + environment + "]");
        }
        diff(then.files(), now.files()).forEach((file, change) -> everything.add(file + " " + word(change)));

        Map<String, Change> changes = diff(then.classes(), now.classes());
        for (String name : changes.keySet()) {
            if (then.sharedClasses().contains(name)) {
                everything.add(name + " " + word(changes.get(name)) + ", and a separate process used it");
            }
            if (name.equals("module-info")) everything.add("module-info " + word(changes.get(name)));
        }

        Map<String, Decision> decisions = new TreeMap<>();
        then.tests().forEach((name, test) -> {
            if (now.classes().containsKey(name)) decisions.put(name, decide(test, changes));
        });
        return new Selection(everything, changes, decisions);
    }

    private static Decision decide(TestRecord test, Map<String, Change> changes) {
        List<String> used = test.classes().stream().filter(changes::containsKey).sorted().toList();
        String reason = null;
        if (test.failed()) reason = "failed in the recording";
        else if (used.isEmpty() && test.scansClasspath() && !changes.isEmpty()) {
            reason = "searches the classpath, and a class changed";
        }
        return new Decision(reason, used);
    }

    private static Map<String, Change> diff(Map<String, String> then, Map<String, String> now) {
        Map<String, Change> result = new TreeMap<>();
        TreeSet<String> all = new TreeSet<>(then.keySet());
        all.addAll(now.keySet());
        for (String name : all) {
            String before = then.get(name), after = now.get(name);
            if (before == null) result.put(name, Change.ADDED);
            else if (after == null) result.put(name, Change.DELETED);
            else if (!Objects.equals(before, after)) result.put(name, Change.CHANGED);
        }
        return result;
    }

    static String word(Change change) {
        return change == Change.ADDED ? "was added" : change == Change.DELETED ? "was deleted" : "changed";
    }

    boolean runs(String test) {
        return !runEverything.isEmpty() || decisions.get(test).run();
    }

    List<String> skipped() {
        return decisions.keySet().stream().filter(t -> !runs(t)).toList();
    }
}
