package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import testscope.Recording.TestRecord;

class StorageTest {
    @TempDir Path dir;

    private final Recording recording = new Recording("Java 21, Windows 11", "2026-12-27T10:00", true,
            Map.of("pom.xml", "aa", "src/test/resources/my data.csv", "bb"), Map.of("shop.Pay", "cc", "shop.PayTest", "dd"),
            Map.of("shop.Pay", "", "shop.PayTest", "app"), Set.of(), Map.of("shop.PayTest", new TestRecord(true, false, Set.of("shop.Pay", "shop.PayTest")),
                    "shop.Pay", new TestRecord(false, true, Set.of())));

    @Test
    void aRecordingSurvivesSavingAndLoading() throws IOException {
        recording.save(dir.resolve("r.tsv"));
        assertEquals(recording, Recording.load(dir.resolve("r.tsv")));
    }

    @Test
    void aTruncatedRecordingIsRejected() throws IOException {
        Path file = dir.resolve("r.tsv");
        recording.save(file);
        List<String> lines = Files.readAllLines(file);
        Files.write(file, lines.subList(0, lines.size() - 2));
        assertThrows(IOException.class, () -> Recording.load(file));
    }

    @Test
    void theSkipListRestoresSurefiresDefaultRuleOnlyWhenItWasOn() throws IOException {
        Path file = dir.resolve("skip.txt");
        SkipList.write(file, List.of("shop.PayTest"), true);
        assertEquals(List.of("**/*$*", "shop/PayTest.java", "shop/PayTest$*.java"), withoutComment(file));
        SkipList.write(file, List.of("shop.PayTest"), false);
        assertEquals(List.of("shop/PayTest.java", "shop/PayTest$*.java"), withoutComment(file));
        SkipList.write(file, List.of(), true);
        assertEquals(List.of(), withoutComment(file));
    }

    @Test
    void theSnapshotCoversConfigAndTestDataButNotDocsOrCompiledSource() throws IOException {
        for (String f : List.of("pom.xml", "README.md", "LICENSE", ".github/workflows/ci.yml", "data/rates.csv", "src/main/java/A.java",
                "src/main/resources/app.properties", "src/test/resources/Sample.java", "src/test/resources/page.md", "src/changes/changes.xml", "src/site/index.html", "NOTICE.txt", "target/x.txt")) {
            write(f, "x");
        }
        Files.createDirectories(dir.resolve("target/classes"));
        Files.write(dir.resolve("target/classes/A.class"), new byte[] {1});
        Snapshot snapshot = Snapshot.take(dir);
        assertEquals(Set.of("pom.xml", "data/rates.csv", "src/main/resources/app.properties", "src/test/resources/Sample.java",
                "src/test/resources/page.md"), snapshot.files().keySet());
        assertEquals(Set.of("A"), snapshot.classes().keySet());
    }

    @Test
    void aProjectCanListFilesThatNoTestReads() throws IOException {
        for (String f : List.of("pom.xml", "scripts/deploy.sh", "scripts/db/init.sql", "data/rates.csv")) write(f, "x");
        write(".testscopeignore", "# not used by tests\nscripts/**\n");
        assertEquals(Set.of(".testscopeignore", "pom.xml", "data/rates.csv"), Snapshot.files(dir).keySet());
    }

    @Test
    void aRecordingCanBeLimitedToSomeModules() {
        assertEquals(Set.of("shop.PayTest"), recording.only(Set.of("app")).classes().keySet());
    }

    private void write(String file, String text) throws IOException {
        Files.createDirectories(dir.resolve(file).getParent());
        Files.writeString(dir.resolve(file), text);
    }

    private static List<String> withoutComment(Path file) throws IOException {
        return Files.readAllLines(file).stream().filter(l -> !l.startsWith("#")).toList();
    }
}
