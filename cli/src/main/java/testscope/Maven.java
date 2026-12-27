package testscope;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs Maven in the user's project. */
final class Maven {
    interface WhileRunning { void tick() throws IOException; }

    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    private final Path root;
    private final List<String> extraArgs;

    Maven(Path root, List<String> extraArgs) {
        this.root = root;
        this.extraArgs = extraArgs;
    }

    /** Everything outside the project that could change how tests behave. */
    static String environment(String javaVersion, String vendor, String os, String extraArgs) {
        String text = "Java " + javaVersion + " " + vendor + ", " + os.toLowerCase(Locale.ROOT);
        return (extraArgs.isEmpty() ? text : text + ", " + extraArgs).replaceAll("\\s+", " ").strip();
    }

    /** Compiles the project and returns its environment. */
    String compile() throws IOException, InterruptedException {
        return readEnvironment(run(null, () -> {}, "-V", "test-compile"));
    }

    String environment() throws IOException, InterruptedException {
        return readEnvironment(run(null, () -> {}, "-v"));
    }

    private String readEnvironment(Path log) throws IOException {
        String out = read(log);
        Matcher java = Pattern.compile("Java version: ([^,]+), vendor: ([^,]+)").matcher(out);
        Matcher os = Pattern.compile("OS name: \"([^\"]+)\"").matcher(out);
        if (!java.find() || !os.find()) throw new UserError("Couldn't read the Java version from Maven's output. See " + log);
        if (java.group(1).startsWith("1.")) {
            throw new UserError("Maven is using Java " + java.group(1) + ". TestScope needs Java 9 or newer.");
        }
        return environment(java.group(1), java.group(2), os.group(1), String.join(" ", extraArgs));
    }

    /** @param jvmOption passed to Maven and to every JVM it starts, whatever the project's pom.xml says */
    void test(String jvmOption, int forks, WhileRunning whileRunning) throws IOException, InterruptedException {
        run(jvmOption, whileRunning, "test", "-DreuseForks=false", "-DforkCount=" + forks, "-Dmaven.test.failure.ignore=true");
    }

    /**
     * Runs "mvn test" with {@link SelectionExtension} inside it, showing Maven's output as it runs.
     * Returns Maven's exit code.
     */
    int testSelected(boolean shadow) throws IOException, InterruptedException {
        List<String> command = command("test", "-Dmaven.ext.class.path=" + jar());
        ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile()).inheritIO();
        builder.environment().put(SelectionExtension.ROOT, root.toString());
        builder.environment().put(SelectionExtension.SHADOW, String.valueOf(shadow));
        builder.environment().put(SelectionExtension.ARGS, String.join(" ", extraArgs));
        return start(builder).waitFor();
    }

    private static Path jar() {
        try {
            return Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> command(String... args) {
        List<String> command = new ArrayList<>(WINDOWS ? List.of("cmd", "/c") : List.of());
        // A project's own Maven wrapper wins. The relative path keeps cmd's quoting rules out of the picture.
        if (Files.exists(root.resolve(WINDOWS ? "mvnw.cmd" : "mvnw"))) command.add(WINDOWS ? ".\\mvnw.cmd" : "./mvnw");
        else command.add("mvn");
        command.add("-B");
        command.addAll(List.of(args));
        command.addAll(extraArgs);
        return command;
    }

    private Path run(String jvmOption, WhileRunning whileRunning, String... args) throws IOException, InterruptedException {
        Path log = root.resolve(".testscope/maven.log");
        ProcessBuilder builder = new ProcessBuilder(command(args)).directory(root.toFile())
                .redirectErrorStream(true).redirectOutput(log.toFile());
        if (jvmOption != null) builder.environment().merge("JAVA_TOOL_OPTIONS", jvmOption, (a, b) -> a + " " + b);
        Process maven = start(builder);
        while (!maven.waitFor(500, TimeUnit.MILLISECONDS)) whileRunning.tick();
        if (maven.exitValue() != 0) {
            List<String> errors = read(log).lines().filter(l -> l.startsWith("[ERROR]")).limit(15).toList();
            throw new UserError("Maven failed.\n" + String.join("\n", errors) + "\nFull output: " + log);
        }
        return log;
    }

    private static Process start(ProcessBuilder builder) {
        try {
            return builder.start();
        } catch (IOException e) {
            throw new UserError("Couldn't start Maven. Is 'mvn' on the PATH? (" + e.getMessage() + ")");
        }
    }

    private static String read(Path log) throws IOException {
        return new String(Files.readAllBytes(log), Charset.defaultCharset());
    }
}
