package testscope;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Works out which log belongs to which test class.
 *
 * A log doesn't say which test it ran, but a test's own log always contains the test itself. So the logs
 * that contain a test are its candidates, and combining all of them can only add classes, never miss one.
 *
 * That alone would be too broad when tests load each other, as a suite class does. If there is exactly one
 * log per test, the candidates can be narrowed safely: a log with a single possible owner belongs to it.
 */
final class LogMatcher {
    private LogMatcher() {}

    /** Tests that appear in no log are left out of the result. */
    static Map<String, List<JvmLog>> match(Set<String> tests, List<JvmLog> logs) {
        Map<JvmLog, Set<String>> owners = new IdentityHashMap<>();
        Map<String, List<JvmLog>> candidates = new TreeMap<>();
        for (JvmLog log : logs) {
            Set<String> possible = new HashSet<>(log.projectClasses());
            possible.retainAll(tests);
            if (possible.isEmpty()) continue;
            owners.put(log, possible);
            for (String test : possible) candidates.computeIfAbsent(test, t -> new ArrayList<>()).add(log);
        }
        boolean oneLogPerTest = owners.size() == tests.size() && candidates.size() == tests.size();
        return oneLogPerTest ? narrow(owners, candidates) : candidates;
    }

    /**
     * Adds the logs of processes that tests started. Such a log doesn't say who started it, so it goes to every
     * test that was running at that moment. Returns the classes of processes that no test can have started.
     */
    static Set<String> addChildProcesses(Map<String, List<JvmLog>> matched, List<JvmLog> children) {
        Set<String> unexplained = new TreeSet<>();
        Map<String, List<JvmLog>> before = new TreeMap<>(matched);
        for (JvmLog child : children) {
            if (child.projectClasses().isEmpty()) continue;
            boolean explained = false;
            for (var entry : before.entrySet()) {
                if (entry.getValue().stream().noneMatch(own -> own.mayHaveStarted(child))) continue;
                List<JvmLog> all = new ArrayList<>(matched.get(entry.getKey()));
                all.add(child);
                matched.put(entry.getKey(), all);
                explained = true;
            }
            if (!explained) unexplained.addAll(child.projectClasses());
        }
        return unexplained;
    }

    private static Map<String, List<JvmLog>> narrow(Map<JvmLog, Set<String>> owners, Map<String, List<JvmLog>> candidates) {
        Map<String, List<JvmLog>> narrowed = new TreeMap<>(candidates);
        Deque<JvmLog> decided = new ArrayDeque<>();
        owners.forEach((log, possible) -> { if (possible.size() == 1) decided.add(log); });
        while (!decided.isEmpty()) {
            JvmLog log = decided.poll();
            // No owner left means some test had two logs after all, so nothing here can be trusted.
            if (owners.get(log).isEmpty()) return candidates;
            String test = owners.get(log).iterator().next();
            narrowed.put(test, List.of(log));
            for (JvmLog other : candidates.get(test)) {
                if (other != log && owners.get(other).remove(test) && owners.get(other).size() <= 1) decided.add(other);
            }
        }
        // A test that is still undecided keeps only the logs that weren't given to another test.
        narrowed.replaceAll((test, own) -> own.stream().filter(log -> owners.get(log).contains(test)).toList());
        return narrowed;
    }
}
