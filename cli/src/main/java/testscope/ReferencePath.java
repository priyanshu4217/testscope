package testscope;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Finds how a test reaches a class, to make a decision understandable. It never affects the decision. */
final class ReferencePath {
    private final Map<String, List<Path>> classFiles;
    private final Map<String, Set<String>> references = new HashMap<>();

    ReferencePath(Map<String, List<Path>> classFiles) {
        this.classFiles = classFiles;
    }

    /** Shortest chain of references through classes the test loaded, or an empty list if the code has none. */
    List<String> find(String test, String target, Set<String> loadedByTest) {
        Map<String, String> cameFrom = new HashMap<>();
        cameFrom.put(test, null);
        Deque<String> queue = new ArrayDeque<>(List.of(test));
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (current.equals(target)) {
                LinkedList<String> path = new LinkedList<>();
                for (String step = current; step != null; step = cameFrom.get(step)) path.addFirst(step);
                return path;
            }
            for (String next : references.computeIfAbsent(current, this::read)) {
                if (loadedByTest.contains(next) && !cameFrom.containsKey(next)) {
                    cameFrom.put(next, current);
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    private Set<String> read(String name) {
        Set<String> found = new TreeSet<>();
        for (Path file : classFiles.getOrDefault(name, List.of())) {
            try {
                found.addAll(ClassFiles.references(Files.readAllBytes(file)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return found;
    }
}
