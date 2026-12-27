package testscope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import testscope.Recording.TestRecord;
import testscope.Selection.Change;
import testscope.Selection.Decision;

public final class Main {
    private static final String USAGE = """
            Usage: java -jar testscope.jar <command> [options] [-- extra Maven arguments]

              record          Run every test and remember which classes each one uses
              run             Run "mvn test", skipping tests that your changes can't affect
              select          Only show which tests your changes affect, and write a skip list
              explain <test>  Show why a test runs or is skipped

            Options:
              -C <folder>     Project folder (default: current folder)
              --forks <n>     record: how many test JVMs to run at once (default: 1)
              --shadow        run: run every test, and report failures that TestScope would have missed
              --no-compile    select, explain: use the classes already in target/""";

    private Path root = Path.of("");
    private int forks = 1;
    private boolean compile = true;
    private boolean shadow;
    private final List<String> positional = new ArrayList<>();
    private final List<String> mavenArgs = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        try {
            System.exit(new Main().run(args));
        } catch (UserError e) {
            System.err.println("testscope: " + e.getMessage());
            System.exit(2);
        }
    }

    private int run(String[] args) throws IOException, InterruptedException {
        parse(args);
        if (!Files.exists(root.resolve("pom.xml"))) {
            throw new UserError("No pom.xml in " + root.toAbsolutePath().normalize() + ".\n\n" + USAGE);
        }
        root = root.toRealPath(); // Maven reports real paths, so links and Windows short names must be resolved
        Files.createDirectories(root.resolve(".testscope"));
        Files.writeString(root.resolve(".testscope/.gitignore"), "*\n");

        String command = positional.get(0);
        boolean explain = command.equals("explain");
        if (positional.size() != (explain ? 2 : 1)) throw unknownCommand();
        switch (command) {
            case "record" -> record();
            case "run" -> { return runTests(); }
            case "select" -> select();
            case "explain" -> explain(positional.get(1));
            default -> throw unknownCommand();
        }
        return 0;
    }

    private UserError unknownCommand() {
        return new UserError("Unknown command: " + String.join(" ", positional) + "\n\n" + USAGE);
    }

    private void parse(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String value = i + 1 < args.length ? args[i + 1] : null;
            switch (args[i]) {
                case "--" -> { mavenArgs.addAll(List.of(args).subList(i + 1, args.length)); i = args.length; }
                case "--no-compile" -> compile = false;
                case "--shadow" -> shadow = true;
                case "-C", "--forks" -> {
                    if (value == null) throw new UserError(args[i] + " needs a value.\n\n" + USAGE);
                    if (args[i].equals("-C")) root = Path.of(value);
                    else if (value.matches("[1-9]\\d{0,2}")) forks = Integer.parseInt(value);
                    else throw new UserError("--forks needs a number from 1 to 999, not '" + value + "'.");
                    i++;
                }
                default -> {
                    if (args[i].startsWith("-")) throw new UserError("Unknown option: " + args[i] + "\n\n" + USAGE);
                    positional.add(args[i]);
                }
            }
        }
        if (positional.isEmpty()) throw new UserError("No command given.\n\n" + USAGE);
    }

    // ---- record ----

    private void record() throws IOException, InterruptedException {
        System.out.println("Running every test class in its own JVM. This is slower than a normal test run.");
        long start = System.nanoTime();
        Recording recording = new Recorder(root, new Maven(root, mavenArgs)).record(forks);
        recording.save(Recording.fileIn(root));

        long failed = recording.tests().values().stream().filter(TestRecord::failed).count();
        double average = recording.tests().values().stream().mapToInt(t -> t.classes().size()).average().orElse(0);
        System.out.printf("Recorded %d test classes in %s. On average, each used %.0f of the project's %d classes.%n",
                recording.tests().size(), RunReport.time((System.nanoTime() - start) / 1e9), average, recording.classes().size());
        if (failed > 0) System.out.println(failed + " failed, so they will run every time until you record again.");
    }

    // ---- run ----

    private int runTests() throws IOException, InterruptedException {
        RunLog.clear(root);
        Files.deleteIfExists(root.resolve(".testscope/report.json"));
        Files.deleteIfExists(root.resolve(".testscope/report.md"));
        long start = System.currentTimeMillis();
        int exit = new Maven(root, mavenArgs).testSelected(shadow);

        RunLog log = RunLog.loadAll(root);
        TestResults results = TestResults.read(root, start);
        if (log.tests.isEmpty() && results.byTest().isEmpty()) {
            System.out.println("\nTestScope: no tests ran.");
            return exit;
        }
        RunReport report = new RunReport(log, results, shadow, (System.currentTimeMillis() - start) / 1000.0);
        report.save(root);
        System.out.println("\nTestScope: " + report.summary());
        if (shadow) {
            System.out.println(report.missed().isEmpty() ? "It would not have missed any failure."
                    : "It would have MISSED these failures: " + String.join(", ", report.missed()));
        }
        System.out.println("Details: " + root.resolve(".testscope/report.md"));
        return exit;
    }

    // ---- select ----

    private void select() throws IOException, InterruptedException {
        Path skipFile = SkipList.fileIn(root);
        SkipList.write(skipFile, List.of(), false); // if anything below fails, an old list must not stay behind

        Recording recording = loadRecording();
        if (recording == null) {
            System.out.println("Run every test: there is no usable recording. Create one with 'record'.");
            printCommand(skipFile);
            return;
        }
        String environment = environment();
        Snapshot now = Snapshot.take(root);
        Selection selection = Selection.decide(recording, environment, now);
        System.out.println("Compared with the recording from " + recording.recordedAt().replace('T', ' ') + ": "
                + (selection.changes().isEmpty() ? "no class changed." : "classes that differ: " + selection.changes().size()));
        printLimited(selection.changes().entrySet().stream().map(c -> c.getKey() + " " + Selection.word(c.getValue())).toList(), 10);

        if (!selection.runEverything().isEmpty()) {
            System.out.println("Run every test, because:");
            printLimited(selection.runEverything(), 10);
        } else {
            Explainer explainer = new Explainer(recording, selection, now);
            selection.decisions().forEach((test, decision) -> {
                if (decision.run()) System.out.println("  RUN  " + test + "  (" + explainer.reason(test) + ")");
            });
            int skipped = selection.skipped().size(), known = selection.decisions().size();
            System.out.printf("Run %d of %d recorded test classes, skip %d. Tests added since the recording also run.%n",
                    known - skipped, known, skipped);
            SkipList.write(skipFile, selection.skipped(), recording.defaultExcludes());
        }
        printCommand(skipFile);
    }

    private void printCommand(Path skipFile) {
        String extra = mavenArgs.isEmpty() ? "" : " " + String.join(" ", mavenArgs);
        System.out.println("\nTo run them:\n  mvn test \"-Dsurefire.excludesFile=" + skipFile + "\"" + extra);
    }

    // ---- explain ----

    private void explain(String wanted) throws IOException, InterruptedException {
        Recording recording = loadRecording();
        if (recording == null) throw new UserError("There is no usable recording. Create one with 'record'.");
        List<String> matches = recording.tests().keySet().stream()
                .filter(t -> t.equals(wanted) || t.endsWith("." + wanted)).toList();
        if (matches.size() > 1) throw new UserError("Several tests match: " + String.join(", ", matches));
        if (matches.isEmpty()) {
            System.out.println(wanted + " isn't in the recording. If it is a test, it always runs.");
            return;
        }

        String test = matches.get(0);
        String environment = environment();
        Snapshot now = Snapshot.take(root);
        Selection selection = Selection.decide(recording, environment, now);
        if (!selection.decisions().containsKey(test)) {
            System.out.println(test + " no longer exists.");
            return;
        }
        Decision decision = selection.decisions().get(test);
        System.out.println((selection.runs(test) ? "RUN   " : "SKIP  ") + test);
        if (!selection.runEverything().isEmpty()) {
            System.out.println("Every test runs, because:");
            printLimited(selection.runEverything(), 10);
        }
        if (decision.reason() != null) System.out.println("It runs because it " + decision.reason() + ".");
        if (!decision.changedUsed().isEmpty()) {
            System.out.println("It uses classes that differ from the recording:");
            Explainer explainer = new Explainer(recording, selection, now);
            for (String name : decision.changedUsed()) {
                Change change = selection.changes().get(name);
                System.out.println("  " + name + " " + Selection.word(change));
                if (!name.equals(test)) System.out.println("    " + describePath(explainer.path(test, name), change));
            }
        } else if (!selection.runs(test)) {
            System.out.println("None of the classes it uses changed.");
        }
        List<String> others = recording.tests().get(test).classes().stream().filter(c -> !c.equals(test)).toList();
        System.out.println("Project classes it used when recorded (" + others.size() + ", besides itself):");
        printLimited(others, 30);
    }

    private static String describePath(List<String> path, Change change) {
        if (!path.isEmpty()) return path.stream().map(Explainer::simple).collect(Collectors.joining(" -> "));
        return change == Change.DELETED ? "used when recorded"
                : "no direct reference in the code, so probably loaded by name (reflection) or by a separate process";
    }

    // ---- shared ----

    /** Returns null if there is no recording, or if it can't be trusted. */
    private Recording loadRecording() {
        Path file = Recording.fileIn(root);
        if (!Files.exists(file)) return null;
        try {
            return Recording.load(file);
        } catch (IOException | RuntimeException e) {
            System.out.println("Warning: couldn't read " + file + " (" + e.getMessage() + ").");
            return null;
        }
    }

    /** Compiles the project too, unless --no-compile was given. */
    private String environment() throws IOException, InterruptedException {
        Maven maven = new Maven(root, mavenArgs);
        return compile ? maven.compile() : maven.environment();
    }

    private static void printLimited(List<String> lines, int limit) {
        lines.stream().limit(limit).forEach(l -> System.out.println("  " + l));
        if (lines.size() > limit) System.out.println("  ... and " + (lines.size() - limit) + " more");
    }
}
