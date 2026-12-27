package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class ReportTest {
    @Test void runsByName() throws Exception { assertEquals("ok", new ReportLoader().run("NightlyReport")); }
}
