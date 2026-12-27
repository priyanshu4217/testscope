package testscope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What a recording run learned.
 *
 * @param environment     Java version, operating system and extra Maven arguments
 * @param recordedAt      for display only
 * @param defaultExcludes whether Surefire was leaving out nested classes by default (see {@link SkipList})
 * @param files           as in {@link Snapshot}
 * @param classes         as in {@link Snapshot}
 * @param modules         as in {@link Snapshot}
 * @param sharedClasses   classes used by a separate process that couldn't be linked to a test
 */
record Recording(String environment, String recordedAt, boolean defaultExcludes, Map<String, String> files,
                 Map<String, String> classes, Map<String, String> modules, Set<String> sharedClasses,
                 Map<String, TestRecord> tests) {

    /** @param classes the project classes this test class loaded, including itself */
    record TestRecord(boolean failed, boolean scansClasspath, Set<String> classes) {}

    private static final String HEADER = "testscope-recording 2";

    static Path fileIn(Path root) {
        return root.resolve(".testscope/recording.tsv");
    }

    /** The part of the recording that is about the given modules. */
    Recording only(Collection<String> wanted) {
        Map<String, String> kept = new TreeMap<>(classes);
        kept.keySet().removeIf(name -> !wanted.contains(modules.get(name)));
        return new Recording(environment, recordedAt, defaultExcludes, files, kept, modules, sharedClasses, tests);
    }

    /** Classes are written once and then referred to by position, which keeps the file small. */
    void save(Path file) throws IOException {
        List<String> out = new ArrayList<>(List.of(HEADER, "environment\t" + environment, "recordedAt\t" + recordedAt,
                "defaultExcludes\t" + defaultExcludes));
        files.forEach((path, hash) -> out.add("file\t" + hash + "\t" + path));
        Map<String, Integer> position = new HashMap<>();
        classes.forEach((name, hash) -> {
            position.put(name, position.size());
            out.add("class\t" + hash + "\t" + name + "\t" + modules.get(name));
        });
        out.add("shared\t" + positions(sharedClasses, position));
        tests.forEach((name, t) -> out.add(String.join("\t", "test", name, "" + t.failed, "" + t.scansClasspath,
                positions(t.classes, position))));
        out.add("end");

        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, out);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Throws if the file is damaged or from another version; callers must then run every test. */
    static Recording load(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        if (lines.isEmpty() || !lines.get(0).equals(HEADER) || !lines.get(lines.size() - 1).equals("end")) {
            throw new IOException("not a complete recording from this version of TestScope");
        }
        String environment = null, recordedAt = null;
        boolean defaultExcludes = false;
        Map<String, String> files = new TreeMap<>(), classes = new TreeMap<>(), modules = new TreeMap<>();
        List<String> names = new ArrayList<>();
        Set<String> shared = new TreeSet<>();
        Map<String, TestRecord> tests = new TreeMap<>();
        for (String line : lines.subList(1, lines.size() - 1)) {
            String[] f = line.split("\t", -1);
            switch (f[0]) {
                case "environment" -> environment = f[1];
                case "recordedAt" -> recordedAt = f[1];
                case "defaultExcludes" -> defaultExcludes = Boolean.parseBoolean(f[1]);
                case "file" -> files.put(f[2], f[1]);
                case "class" -> { classes.put(f[2], f[1]); modules.put(f[2], f[3]); names.add(f[2]); }
                case "shared" -> shared = names(f[1], names);
                case "test" -> tests.put(f[1],
                        new TestRecord(Boolean.parseBoolean(f[2]), Boolean.parseBoolean(f[3]), names(f[4], names)));
                default -> throw new IOException("unknown entry: " + f[0]);
            }
        }
        return new Recording(environment, recordedAt, defaultExcludes, files, classes, modules, shared, tests);
    }

    private static String positions(Set<String> names, Map<String, Integer> position) {
        return String.join(" ", names.stream().map(position::get).sorted().map(String::valueOf).toList());
    }

    private static Set<String> names(String positions, List<String> names) {
        Set<String> result = new TreeSet<>();
        for (String p : positions.split(" ")) if (!p.isEmpty()) result.add(names.get(Integer.parseInt(p)));
        return result;
    }
}
