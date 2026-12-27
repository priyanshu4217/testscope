package testscope;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What {@link SelectionExtension} decided. It writes one file per module, and "run" reads them all afterwards. */
final class RunLog {
    /** @param path how the test reaches the first changed class, or empty */
    record Choice(boolean run, String reason, List<String> path) {}

    final Set<String> runEverything = new TreeSet<>();
    final Map<String, String> changes = new TreeMap<>();
    final Map<String, Choice> tests = new TreeMap<>();

    static Path dir(Path root) {
        return root.resolve(".testscope/run");
    }

    static String fileName(String module) {
        return module.isEmpty() ? "root" : module.replace('/', '+');
    }

    /** Removes the results of an earlier run. */
    static void clear(Path root) throws IOException {
        Files.createDirectories(dir(root));
        try (DirectoryStream<Path> old = Files.newDirectoryStream(dir(root))) {
            for (Path file : old) Files.delete(file);
        }
    }

    void save(Path root, String module) throws IOException {
        List<String> lines = new ArrayList<>();
        runEverything.forEach(r -> lines.add("all\t" + r.replaceAll("\\s+", " ")));
        changes.forEach((name, word) -> lines.add("change\t" + name + "\t" + word));
        tests.forEach((name, c) -> lines.add(String.join("\t", "test", name, "" + c.run, c.reason, String.join(" ", c.path))));
        Files.write(dir(root).resolve(fileName(module) + ".tsv"), lines);
    }

    static RunLog loadAll(Path root) throws IOException {
        RunLog all = new RunLog();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir(root), "*.tsv")) {
            for (Path file : files) {
                for (String line : Files.readAllLines(file)) {
                    String[] f = line.split("\t", -1);
                    switch (f[0]) {
                        case "all" -> all.runEverything.add(f[1]);
                        case "change" -> all.changes.put(f[1], f[2]);
                        default -> all.tests.put(f[1], new Choice(Boolean.parseBoolean(f[2]), f[3],
                                f[4].isEmpty() ? List.of() : List.of(f[4].split(" "))));
                    }
                }
            }
        }
        return all;
    }
}
