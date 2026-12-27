package shop.app;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class ExportTest {
    @Test void runsAsItsOwnProcess() throws Exception {
        String classes = java.nio.file.Path.of(Greeting.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        String java = System.getProperty("java.home") + "/bin/java";
        Process job = new ProcessBuilder(java, "-cp", classes, "shop.app.ExportJob").start();
        assertEquals("exported", new String(job.getInputStream().readAllBytes()).trim());
    }
}
