package testscope;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;

/**
 * What one JVM loaded, read from its class-load log.
 *
 * @param projectClasses the project's own classes that were loaded
 * @param scansClasspath whether it loaded a library that finds classes by searching the classpath
 * @param started        when the JVM started, in seconds since 1970
 * @param ended          when it was first seen to have ended, so never too early
 */
record JvmLog(Kind kind, Set<String> projectClasses, boolean scansClasspath, long started, long ended) {

    enum Kind { MAVEN, TEST, OTHER }

    /** Present in Maven's own JVM. Maven also looks at test classes, but it doesn't run them. */
    private static final String MAVEN_MARKER = "org.codehaus.plexus.classworlds.launcher.Launcher";
    /** Present in the JVMs that Surefire starts to run tests. */
    private static final String SUREFIRE_MARKER = "org.apache.maven.surefire.booter.ForkedBooter";

    /**
     * Libraries that read class files without loading them, so the log can't show which ones mattered.
     * A test that uses one of these runs again whenever any class changes.
     */
    private static final Set<String> SCANNERS = Set.of(
            "org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider",
            "org.reflections.Reflections",
            "io.github.classgraph.ClassGraph",
            "com.google.common.reflect.ClassPath",
            "org.jboss.jandex.Indexer",
            "com.tngtech.archunit.core.importer.ClassFileImporter");

    /** JVM option that writes the log. The file name holds the process id and start time, so names never clash. */
    static String jvmOption(Path logDir) {
        // Rotation is off (filecount=0): by default the JVM starts overwriting the log after 20 MB.
        return "'-Xlog:class+load:file=\"" + logDir.resolve("%p-%t.log") + "\":none:filecount=0'";
    }

    static long processId(Path log) {
        return Long.parseLong(log.getFileName().toString().split("-", 2)[0]);
    }

    private static long startTime(Path log) {
        String time = log.getFileName().toString().split("-", 2)[1].replace(".log", "");
        return LocalDateTime.parse(time, DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                .atZone(ZoneId.systemDefault()).toEpochSecond();
    }

    static JvmLog read(Path log, Set<String> knownProjectClasses) throws IOException {
        long ended = System.currentTimeMillis() / 1000;
        Set<String> used = new HashSet<>();
        boolean maven = false, surefire = false, scans = false;
        // InputStreamReader replaces bytes it can't decode instead of failing.
        try (BufferedReader lines = new BufferedReader(
                new InputStreamReader(Files.newInputStream(log), StandardCharsets.UTF_8))) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                int end = line.indexOf(" source:");
                if (end < 0) continue;
                String name = line.substring(0, end);
                if (knownProjectClasses.contains(name)) used.add(name);
                maven |= name.equals(MAVEN_MARKER);
                surefire |= name.equals(SUREFIRE_MARKER);
                scans |= SCANNERS.contains(name);
            }
        }
        return new JvmLog(maven ? Kind.MAVEN : surefire ? Kind.TEST : Kind.OTHER, used, scans, startTime(log), ended);
    }

    /** Whether this JVM was running when the other one started. Start times are only known to the second. */
    boolean mayHaveStarted(JvmLog other) {
        return started - 1 <= other.started && other.started <= ended + 1;
    }
}
