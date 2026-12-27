package testscope;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The state of a project right now.
 *
 * @param files      fingerprint of each file that compiled classes don't cover, such as pom.xml and config
 * @param classes    fingerprint of each compiled class, by class name
 * @param classFiles where each class was found (more than one place if two modules share a class name)
 * @param modules    the module of each class, as a path from the project folder; "" is the project folder itself
 */
record Snapshot(Map<String, String> files, Map<String, String> classes, Map<String, List<Path>> classFiles,
                Map<String, String> modules) {

    private static final Set<String> IGNORED_DIRS =
            Set.of("target", ".git", ".testscope", ".idea", ".vscode", ".settings", "node_modules");

    /** Source code: a change that matters shows up in the compiled classes. */
    private static final Pattern COMPILED_SOURCE =
            Pattern.compile("(.*/)?src/[^/]+/(java|kotlin|groovy|scala)/.*\\.(java|kt|groovy|scala)");

    /** Documentation. Under src it could be test data, except in Maven's own folders for the website and changelog. */
    private static final Pattern DOCS = Pattern.compile("(.*/)?src/(site|changes)/.*"
            + "|(?!(.*/)?src/)((.*/)?([^/]*\\.(md|adoc)|(LICENSE|NOTICE|CHANGELOG|RELEASE-NOTES)[^/]*"
            + "|\\.gitignore|\\.gitattributes|\\.editorconfig)|\\.github/.*)");

    /** Class files don't change while TestScope runs, so each one is read once. */
    private static final Map<Path, String> FINGERPRINTS = new ConcurrentHashMap<>();

    static Snapshot take(Path root) throws IOException {
        Snapshot snapshot = take(root, files(root), modules(root));
        if (snapshot.classes.isEmpty()) {
            throw new UserError("No compiled classes found under " + root + " (looked in target/classes).");
        }
        return snapshot;
    }

    /** Looks only at the classes of the given modules. */
    static Snapshot take(Path root, Map<String, String> files, Collection<Path> modules) throws IOException {
        Map<String, List<Path>> classFiles = new TreeMap<>();
        Map<String, String> moduleOf = new TreeMap<>();
        for (Path module : modules) {
            for (String dir : List.of("target/classes", "target/test-classes")) {
                Path output = module.resolve(dir);
                if (!Files.isDirectory(output)) continue;
                try (Stream<Path> found = Files.walk(output)) {
                    for (Path file : found.filter(f -> f.toString().endsWith(".class")).toList()) {
                        String path = slashes(output.relativize(file));
                        String name = path.substring(0, path.length() - ".class".length()).replace('/', '.');
                        classFiles.computeIfAbsent(name, n -> new ArrayList<>()).add(file);
                        moduleOf.put(name, slashes(root.relativize(module)));
                    }
                }
            }
        }
        Map<String, String> classes = new TreeMap<>();
        for (var entry : classFiles.entrySet()) {
            List<String> prints = new ArrayList<>();
            for (Path file : entry.getValue()) prints.add(fingerprint(file));
            classes.put(entry.getKey(), prints.stream().sorted().collect(Collectors.joining("+")));
        }
        return new Snapshot(files, classes, classFiles, moduleOf);
    }

    private static String fingerprint(Path file) throws IOException {
        String known = FINGERPRINTS.get(file);
        if (known == null) FINGERPRINTS.put(file, known = ClassFiles.fingerprint(Files.readAllBytes(file)));
        return known;
    }

    /** Fingerprints of the files that could affect tests but aren't compiled. */
    static Map<String, String> files(Path root) throws IOException {
        List<PathMatcher> ignored = ignoredByUser(root);
        Map<String, String> files = new TreeMap<>();
        for (String name : projectFiles(root)) {
            if (COMPILED_SOURCE.matcher(name).matches() || DOCS.matcher(name).matches()) continue;
            if (ignored.stream().anyMatch(i -> i.matches(Path.of(name)))) continue;
            files.put(name, ClassFiles.sha256(Files.readAllBytes(root.resolve(name))));
        }
        return files;
    }

    /** .testscopeignore holds one pattern per line, such as docs/**, for files that can't affect any test. */
    private static List<PathMatcher> ignoredByUser(Path root) throws IOException {
        Path file = root.resolve(".testscopeignore");
        if (!Files.exists(file)) return List.of();
        return Files.readAllLines(file).stream().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#"))
                .map(pattern -> FileSystems.getDefault().getPathMatcher("glob:" + pattern)).toList();
    }

    /** Folders that contain a pom.xml. */
    static List<Path> modules(Path root) throws IOException {
        return walk(root).stream().filter(f -> f.equals("pom.xml") || f.endsWith("/pom.xml"))
                .map(f -> root.resolve(f).getParent()).toList();
    }

    /** Uses Git's view of the project when there is one, so ignored files such as logs don't count. */
    private static List<String> projectFiles(Path root) throws IOException {
        List<String> tracked = gitFiles(root);
        return tracked.contains("pom.xml") ? tracked : walk(root);
    }

    private static List<String> gitFiles(Path root) throws IOException {
        String out = Git.read(root, "ls-files", "-z", "--cached", "--others", "--exclude-standard");
        return Stream.of(out.split("\0")).distinct()
                .filter(f -> !f.isEmpty() && !f.startsWith(".testscope/") && Files.isRegularFile(root.resolve(f)))
                .toList();
    }

    private static List<String> walk(Path root) throws IOException {
        List<String> files = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                boolean skip = !dir.equals(root) && IGNORED_DIRS.contains(dir.getFileName().toString());
                return skip ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile()) files.add(slashes(root.relativize(file)));
                return FileVisitResult.CONTINUE;
            }
        });
        return files;
    }

    static String slashes(Path path) {
        return path.toString().replace('\\', '/');
    }
}
