package testscope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Tells Surefire which tests to leave out. It names tests to skip, not tests to run, so any
 * test that TestScope doesn't know about still runs.
 */
final class SkipList {
    private SkipList() {}

    static Path fileIn(Path root) {
        return root.resolve(".testscope/skip.txt");
    }

    static void write(Path file, List<String> tests, boolean defaultRule) throws IOException {
        List<String> lines = new ArrayList<>(List.of("# Written by testscope select. Surefire skips these tests."));
        lines.addAll(patterns(tests, defaultRule));
        Files.write(file, lines);
    }

    /**
     * @param defaultRule Surefire normally leaves out nested classes, which run as part of their outer class.
     *                    Giving it any pattern turns that rule off, so it has to be added back.
     */
    static List<String> patterns(List<String> tests, boolean defaultRule) {
        List<String> patterns = new ArrayList<>();
        if (!tests.isEmpty() && defaultRule) patterns.add("**/*$*");
        for (String test : tests) {
            patterns.add(test.replace('.', '/') + ".java");
            patterns.add(test.replace('.', '/') + "$*.java");
        }
        return patterns;
    }
}
