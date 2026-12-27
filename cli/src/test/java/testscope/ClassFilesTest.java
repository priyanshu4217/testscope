package testscope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClassFilesTest {
    @TempDir Path dir;

    @Test
    void ignoresCommentsAndBlankLines() throws Exception {
        assertEquals(fingerprint("class A {\n int f() { return 1; }\n}"),
                fingerprint("// a comment\n\nclass A {\n\n /** docs */\n int f() {\n return 1; }\n}"));
    }

    @Test
    void noticesChangedCode() throws Exception {
        assertNotEquals(fingerprint("class A { int f() { return 1; } }"), fingerprint("class A { int f() { return 2; } }"));
    }

    @Test
    void noticesARenamedParameterBecauseFrameworksCanReadIt() throws Exception {
        assertNotEquals(fingerprint("class A { void f(int id) {} }"), fingerprint("class A { void f(int userId) {} }"));
    }

    @Test
    void noticesAChangedAnnotation() throws Exception {
        assertNotEquals(fingerprint("@Deprecated class A {}"), fingerprint("class A {}"));
    }

    @Test
    void stillFingerprintsAFileItCannotRead() {
        assertNotEquals(ClassFiles.fingerprint(new byte[] {1}), ClassFiles.fingerprint(new byte[] {2}));
    }

    @Test
    void findsReferencedClasses() throws Exception {
        assertTrue(ClassFiles.references(compile("class A { Object f() { return new java.util.ArrayList<String>(); } }"))
                .contains("java.util.ArrayList"));
    }

    private String fingerprint(String source) throws Exception {
        return ClassFiles.fingerprint(compile(source));
    }

    private byte[] compile(String source) throws Exception {
        Path file = Files.writeString(dir.resolve("A.java"), source);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-parameters", "-g:source,lines", file.toString()));
        return Files.readAllBytes(dir.resolve("A.class"));
    }
}
