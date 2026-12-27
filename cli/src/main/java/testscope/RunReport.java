package testscope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The outcome of one "run": report.json for the server, report.md for a pull request comment. */
final class RunReport {
    /** @param outcome PASSED, FAILED or SKIPPED */
    record Row(boolean selected, String reason, List<String> path, String outcome, double seconds) {}

    private final RunLog log;
    private final boolean shadow;
    private final double seconds;
    final Map<String, Row> rows = new TreeMap<>();

    RunReport(RunLog log, TestResults results, boolean shadow, double seconds) {
        this.log = log;
        this.shadow = shadow;
        this.seconds = seconds;
        log.tests.forEach((test, choice) -> rows.put(test, new Row(choice.run(), choice.reason(), choice.path(), "SKIPPED", 0)));
        results.byTest().forEach((test, result) -> {
            Row known = rows.get(test);
            String outcome = result.failed() ? "FAILED" : "PASSED";
            rows.put(test, known == null ? new Row(true, "not in the recording", List.of(), outcome, result.seconds())
                    : new Row(known.selected, known.reason, known.path, outcome, result.seconds()));
        });
    }

    long selected() {
        return rows.values().stream().filter(Row::selected).count();
    }

    List<String> failed() {
        return rows.entrySet().stream().filter(e -> e.getValue().outcome.equals("FAILED")).map(Map.Entry::getKey).toList();
    }

    /** Tests that failed although TestScope would have skipped them. Only shadow mode can find these. */
    List<String> missed() {
        return rows.entrySet().stream().filter(e -> !e.getValue().selected && e.getValue().outcome.equals("FAILED"))
                .map(Map.Entry::getKey).toList();
    }

    void save(Path root) throws IOException {
        Files.writeString(root.resolve(".testscope/report.json"), Json.write(json(root)));
        Files.writeString(root.resolve(".testscope/report.md"), markdown());
    }

    private Map<String, Object> json(Path root) throws IOException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("project", env("GITHUB_REPOSITORY", root.getFileName().toString()));
        json.put("commit", env("TESTSCOPE_COMMIT", Git.read(root, "rev-parse", "HEAD").strip()));
        json.put("branch", env("GITHUB_HEAD_REF", env("GITHUB_REF_NAME", Git.read(root, "rev-parse", "--abbrev-ref", "HEAD").strip())));
        json.put("title", Git.read(root, "log", "-1", "--format=%s").strip());
        json.put("startedAt", Instant.now().minusMillis((long) (seconds * 1000)).truncatedTo(ChronoUnit.SECONDS).toString());
        json.put("mode", shadow ? "SHADOW" : "SELECT");
        json.put("seconds", seconds);
        json.put("runEverything", List.copyOf(log.runEverything));
        json.put("changes", log.changes);
        List<Object> tests = new ArrayList<>();
        rows.forEach((name, row) -> {
            Map<String, Object> test = new LinkedHashMap<>();
            test.put("name", name);
            test.put("selected", row.selected);
            test.put("reason", row.reason);
            test.put("path", row.path);
            test.put("outcome", row.outcome);
            test.put("seconds", row.seconds);
            tests.add(test);
        });
        json.put("tests", tests);
        return json;
    }

    private static String env(String name, String otherwise) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? otherwise : value;
    }

    /** One line for the console and the pull request. */
    String summary() {
        if (!log.runEverything.isEmpty()) return "Ran all " + rows.size() + " test classes, because " + log.runEverything.iterator().next() + ".";
        return shadow ? "Shadow mode: ran all " + rows.size() + " test classes. TestScope would have run " + selected() + "."
                : "Ran " + selected() + " of " + rows.size() + " test classes and skipped " + (rows.size() - selected()) + ".";
    }

    private String markdown() {
        StringBuilder md = new StringBuilder("<!-- testscope -->\n### TestScope\n\n" + summary() + "\n\n");
        md.append("| Failed | ").append(shadow ? "Missed by TestScope | " : "").append("Total time |\n|---|---|").append(shadow ? "---|" : "").append("\n");
        md.append("| ").append(failed().size()).append(" | ").append(shadow ? missed().size() + " | " : "").append(time(seconds)).append(" |\n");
        if (!failed().isEmpty()) {
            md.append("\n**Failed:** ").append(String.join(", ", failed().stream().map(t -> "`" + t + "`").toList())).append("\n");
        }
        if (!missed().isEmpty()) {
            md.append("\n**Would have been missed:** ").append(String.join(", ", missed().stream().map(t -> "`" + t + "`").toList()))
                    .append(". Either the test is flaky or it depends on something TestScope can't see.\n");
        }
        if (log.runEverything.isEmpty() && selected() > 0) {
            md.append("\n<details><summary>Why these tests were selected</summary>\n\n| Test | Reason |\n|---|---|\n");
            rows.entrySet().stream().filter(e -> e.getValue().selected).limit(50)
                    .forEach(e -> md.append("| `").append(Explainer.simple(e.getKey())).append("` | ").append(e.getValue().reason).append(" |\n"));
            if (selected() > 50) md.append("\n...and ").append(selected() - 50).append(" more.\n");
            md.append("\n</details>\n");
        } else if (log.runEverything.size() > 1) {
            md.append("\nOther reasons: ").append(String.join("; ", log.runEverything.stream().skip(1).limit(5).toList())).append("\n");
        }
        return md.toString();
    }

    static String time(double seconds) {
        long s = Math.round(seconds);
        return s < 60 ? s + " s" : s / 60 + " min " + s % 60 + " s";
    }
}
