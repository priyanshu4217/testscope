package testscope;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import testscope.Recording.TestRecord;

/** Runs every test class in its own JVM and works out which project classes each one used. */
final class Recorder {
    private final Path root;
    private final Maven maven;

    Recorder(Path root, Maven maven) {
        this.root = root;
        this.maven = maven;
    }

    Recording record(int forks) throws IOException, InterruptedException {
        String environment = maven.compile();
        Snapshot snapshot = Snapshot.take(root);

        long start = System.currentTimeMillis();
        Path logDir = Files.createTempDirectory("testscope");
        List<JvmLog> logs = new ArrayList<>();
        try {
            // Logs are read and deleted as each JVM ends, because a large suite can write gigabytes.
            maven.test(JvmLog.jvmOption(logDir), forks, () -> collect(logDir, snapshot, logs, false));
        } finally {
            collect(logDir, snapshot, logs, true);
            deleteQuietly(logDir);
        }

        TestResults results = TestResults.read(root, start);
        Set<String> ran = new TreeSet<>(results.byTest().keySet());
        ran.retainAll(snapshot.classes().keySet());
        if (ran.isEmpty()) throw new UserError("Maven ran no tests, so there is nothing to record.");

        List<JvmLog> testLogs = logs.stream().filter(l -> l.kind() == JvmLog.Kind.TEST).toList();
        List<JvmLog> otherLogs = logs.stream().filter(l -> l.kind() == JvmLog.Kind.OTHER).toList();
        Map<String, List<JvmLog>> matched = LogMatcher.match(ran, testLogs);
        Set<String> shared = LogMatcher.addChildProcesses(matched, otherLogs);

        Map<String, TestRecord> tests = new TreeMap<>();
        matched.forEach((test, own) -> {
            Set<String> classes = new TreeSet<>();
            own.forEach(l -> classes.addAll(l.projectClasses()));
            boolean scans = own.stream().anyMatch(JvmLog::scansClasspath);
            tests.put(test, new TestRecord(results.byTest().get(test).failed(), scans, classes));
        });

        warn(ran, tests, testLogs.size());
        // More JVMs than test classes means nested classes ran on their own, so the default rule was off.
        boolean defaultExcludes = !pomSetsExcludes() && !(results.nested() && testLogs.size() > ran.size());
        return new Recording(environment, LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).toString(), defaultExcludes,
                snapshot.files(), snapshot.classes(), snapshot.modules(), shared, tests);
    }

    private static void warn(Set<String> ran, Map<String, TestRecord> tests, int jvms) {
        Set<String> unrecorded = new TreeSet<>(ran);
        unrecorded.removeAll(tests.keySet());
        if (!unrecorded.isEmpty()) {
            System.out.println("Warning: couldn't tell what these tests used, so they will always run: " + String.join(", ", unrecorded));
        }
        if (jvms < tests.size()) {
            System.out.println("Warning: " + tests.size() + " test classes shared " + jvms + " JVM(s), so they will be selected too often. "
                    + "The project's pom.xml probably sets reuseForks or forkCount itself.");
        }
    }

    private static void collect(Path logDir, Snapshot snapshot, List<JvmLog> logs, boolean finished) throws IOException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(logDir, "*.log")) {
            for (Path file : files) {
                if (!finished && ProcessHandle.of(JvmLog.processId(file)).isPresent()) continue;
                logs.add(JvmLog.read(file, snapshot.classes().keySet()));
                deleteQuietly(file);
            }
        }
    }

    /** If a pom.xml has its own excludes, Surefire's default rule was already off. */
    private boolean pomSetsExcludes() throws IOException {
        for (Path module : Snapshot.modules(root)) {
            if (Files.readString(module.resolve("pom.xml")).contains("<exclude")) return true;
        }
        return false;
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException stillInUse) {
            path.toFile().deleteOnExit();
        }
    }
}
