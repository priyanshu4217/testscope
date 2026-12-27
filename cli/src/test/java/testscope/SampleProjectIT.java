package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Uses the packaged jar on a copy of src/test/sample, with a real Maven.
 * The important check is {@link #breakIt}: "testscope run" must fail the same tests as a full run.
 */
class SampleProjectIT {
    private static final String CORE = "core/src/main/java/shop/core/";
    /** Without this, Maven would stop at the first module with a failing test. */
    private static final String KEEP_GOING = "-Dmaven.test.failure.ignore=true";
    private static final Path JAR = Path.of("target/testscope.jar").toAbsolutePath();

    @TempDir static Path temp;
    static Path shop;

    private final List<Runnable> undo = new ArrayList<>();

    @BeforeAll
    static void record() throws Exception {
        shop = temp.resolve("my shop"); // the space is deliberate
        Path sample = Path.of("src/test/sample");
        try (Stream<Path> files = Files.walk(sample)) {
            for (Path file : files.toList()) Files.copy(file, shop.resolve(sample.relativize(file).toString()));
        }
        Files.writeString(shop.resolve(".gitignore"), "target/\nlogs/\n");
        run(shop, Map.of(), List.of("git", "init", "-q"));
        String out = testscope("record", "--forks", "4");
        assertTrue(out.contains("Recorded 15 test classes"), out);
        assertFalse(out.contains("Warning"), out);
    }

    @AfterEach
    void restore() {
        undo.forEach(Runnable::run);
    }

    // ---- edits that break something: compare with a full run ----

    @Test
    void sharedLogic() throws Exception {
        breakIt(CORE + "PaymentService.java", "cents + ", "cents - ",
                "PaymentServiceTest", "RefundTest", "CheckoutTest", "BigCheckoutTest");
    }

    @Test
    void codeThatThrowsAtOnce() throws Exception { // the case JaCoCo missed
        breakIt(CORE + "AmountParser.java", "return Integer.parseInt(text);",
                "try { return Integer.parseInt(text); } catch (NumberFormatException e) { return 0; }",
                "AmountParserTest", "InvoiceTest");
    }

    @Test
    void staticInitializer() throws Exception {
        breakIt(CORE + "FeeTable.java", "\"card\", 30", "\"card\", 31",
                "PaymentServiceTest", "RefundTest", "CheckoutTest", "BigCheckoutTest");
    }

    @Test
    void annotationReadWhileRunning() throws Exception {
        breakIt(CORE + "Audited.java", "\"high\"", "\"low\"", "RefundTest");
    }

    @Test
    void constantCopiedByTheCompiler() throws Exception {
        breakIt(CORE + "Limits.java", "10", "9", "CartTest");
    }

    @Test
    void classLoadedByName() throws Exception {
        breakIt(CORE + "NightlyReport.java", "\"ok\"", "\"late\"", "ReportTest");
        assertTrue(testscope("explain", "ReportTest").contains("probably loaded by name"));
    }

    @Test
    void newSpringComponent() throws Exception {
        write("wired/src/main/java/shop/wired/SecondClock.java",
                "package shop.wired;\n\n@org.springframework.stereotype.Component\npublic class SecondClock extends Clock {}\n");
        assertRunFindsEveryFailure("ContextTest");
        assertEquals(Set.of("ContextTest"), selectedByLastRun());
    }

    @Test
    void codeUsedByASeparateProcess() throws Exception {
        edit("app/src/main/java/shop/app/ExportJob.java", "exported", "failed");
        assertRunFindsEveryFailure("ExportTest");
        // Tests that ran at the same moment as ExportTest are selected too, but not the whole suite.
        assertTrue(selectedByLastRun().size() < 10, selectedByLastRun().toString());
    }

    // ---- edits that should select little or nothing ----

    @Test
    void commentsAndDocsSelectNothing() throws Exception {
        edit(CORE + "PaymentService.java", "public class", "/** Adds the fee.\n * Twice. */\npublic class");
        edit("README.md", "Shop", "The shop");
        write("logs/today.log", "ignored by Git");
        assertSelected();
    }

    @Test
    void unrelatedTestsAreSkippedAndExplained() throws Exception {
        edit("app/src/main/java/shop/app/Greeting.java", "Hello ", "Hi ");
        assertSelected("GreetingTest", "BigCheckoutTest", "ExportTest", "ContextTest");
        String run = testscope("explain", "BigCheckoutTest"), skip = testscope("explain", "shop.core.LoginTest");
        assertTrue(run.startsWith("RUN ") && run.contains("BigCheckoutTest -> Greeting"), run);
        assertTrue(skip.startsWith("SKIP ") && skip.contains("shop.core.LoginService"), skip);
    }

    @Test
    void aNewTestRunsEvenThoughItWasNeverRecorded() throws Exception {
        write("core/src/test/java/shop/core/NewTest.java", "package shop.core;\n\nclass NewTest {\n"
                + "    @org.junit.jupiter.api.Test void runs() { org.junit.jupiter.api.Assertions.fail(); }\n}\n");
        assertRunFindsEveryFailure("NewTest");
        assertEquals(Set.of(), selectedByLastRun());
    }

    @Test
    void theSkipListFromSelectWorksToo() throws Exception {
        edit(CORE + "Limits.java", "10", "9");
        assertSelected("CartTest", "ContextTest");
        assertEquals(Set.of("CartTest"), failures("-Dsurefire.excludesFile=" + shop.resolve(".testscope/skip.txt")));
    }

    @Test
    void worksThroughALinkToTheProject() throws Exception {
        Path link = temp.resolve("link");
        if (System.getProperty("os.name").startsWith("Windows")) {
            run(temp, Map.of(), List.of("cmd", "/c", "mklink", "/J", link.toString(), shop.toString()));
        } else {
            Files.createSymbolicLink(link, shop);
        }
        String out = run(link, Map.of(), testscopeCommand("run"));
        assertTrue(out.contains("Ran 0 of 15 test classes and skipped 15."), out);
    }

    @Test
    void shadowModeReportsAFailureItWouldHaveMissed() throws Exception {
        String out = run(shop, Map.of("SHOP_REGION", "moon"), testscopeCommand("run", "--shadow"));
        assertTrue(out.contains("Shadow mode: ran all 15 test classes. TestScope would have run 0."), out);
        assertTrue(out.contains("MISSED these failures: shop.app.RegionTest"), out);
        assertTrue(Files.readString(shop.resolve(".testscope/report.md")).contains("Would have been missed"));
    }

    // ---- changes that need the full suite ----

    @Test
    void configurationRunsEverything() throws Exception {
        edit("core/src/main/resources/shop.properties", "INR", "EUR");
        String out = testscope("select");
        assertTrue(out.contains("Run every test") && out.contains("shop.properties changed"), out);
        assertEquals(1, Files.readAllLines(shop.resolve(".testscope/skip.txt")).size()); // only the comment
    }

    @Test
    void otherMavenArgumentsRunEverything() throws Exception {
        assertTrue(testscope("select", "-Dregion=eu").contains("environment changed"));
    }

    @Test
    void aFailedSelectLeavesNoOldSkipListBehind() throws Exception {
        assertSelected();
        assertTrue(Files.readString(shop.resolve(".testscope/skip.txt")).contains("LoginTest"));
        edit(CORE + "Cart.java", "return", "retrun");
        String out = testscope("select");
        assertTrue(out.contains("Maven failed"), out);
        assertFalse(Files.readString(shop.resolve(".testscope/skip.txt")).contains("LoginTest"));
    }

    // ---- helpers ----

    private void breakIt(String file, String from, String to, String... expected) throws Exception {
        edit(file, from, to);
        assertRunFindsEveryFailure();
        assertEquals(new TreeSet<>(Set.of(expected)), selectedByLastRun());
    }

    private static void assertRunFindsEveryFailure(String... mustFail) throws Exception {
        Set<String> selected = failuresIn(testscope("run")), full = failures();
        assertFalse(full.isEmpty(), "the edit was meant to break a test");
        assertTrue(full.containsAll(Set.of(mustFail)), full.toString());
        assertEquals(full, selected);
    }

    private static Set<String> selectedByLastRun() throws IOException {
        Set<String> selected = new TreeSet<>();
        RunLog.loadAll(shop).tests.forEach((name, choice) -> { if (choice.run()) selected.add(Explainer.simple(name)); });
        return selected;
    }

    private static void assertSelected(String... expected) throws Exception {
        String out = testscope("select");
        Set<String> selected = new TreeSet<>();
        out.lines().filter(l -> l.startsWith("  RUN ")).forEach(l -> selected.add(Explainer.simple(l.trim().split("\\s+")[1])));
        assertEquals(new TreeSet<>(Set.of(expected)), selected, out);
        assertTrue(out.contains("Run " + expected.length + " of 15 "), out);
    }

    /** Test classes that fail in a plain Maven run. */
    private static Set<String> failures(String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("mvn", "-B", "test", KEEP_GOING));
        if (System.getProperty("os.name").startsWith("Windows")) command.addAll(0, List.of("cmd", "/c"));
        command.addAll(List.of(args));
        return failuresIn(run(shop, Map.of(), command));
    }

    private static Set<String> failuresIn(String mavenOutput) {
        Set<String> failed = new TreeSet<>();
        mavenOutput.lines().filter(l -> l.contains("<<< FAILURE! -- in ") || l.contains("<<< ERROR! -- in "))
                .forEach(l -> failed.add(l.replaceAll(".*\\.", "").replaceAll("\\$.*", "")));
        return failed;
    }

    private void edit(String file, String from, String to) throws IOException {
        Path path = shop.resolve(file);
        String before = Files.readString(path);
        assertTrue(before.contains(from), file);
        undo.add(() -> unchecked(() -> Files.writeString(path, before)));
        Files.writeString(path, before.replace(from, to));
    }

    private void write(String file, String text) throws IOException {
        Path path = shop.resolve(file);
        Files.createDirectories(path.getParent());
        undo.add(() -> unchecked(() -> { Files.delete(path); return null; }));
        Files.writeString(path, text);
    }

    private static void unchecked(java.util.concurrent.Callable<?> action) {
        try {
            action.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String testscope(String... args) throws Exception {
        return run(shop, Map.of(), testscopeCommand(args));
    }

    /** Arguments that start with -D go to Maven. */
    private static List<String> testscopeCommand(String... args) {
        List<String> command = new ArrayList<>(List.of(System.getProperty("java.home") + "/bin/java", "-jar", JAR.toString()));
        Stream.of(args).filter(a -> !a.startsWith("-D")).forEach(command::add);
        command.addAll(List.of("--", KEEP_GOING));
        Stream.of(args).filter(a -> a.startsWith("-D")).forEach(command::add);
        return command;
    }

    private static String run(Path dir, Map<String, String> environment, List<String> command) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true);
        builder.environment().putAll(environment);
        Process process = builder.start();
        String out = new String(process.getInputStream().readAllBytes(), Charset.defaultCharset());
        process.waitFor();
        return out;
    }
}
