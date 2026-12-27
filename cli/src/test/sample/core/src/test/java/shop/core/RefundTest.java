package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class RefundTest {
    @Test void refunds() { assertEquals(-105, new RefundService().refund(100)); }

    @Nested class AuditTest {
        @Test void isAudited() { assertEquals("high", RefundService.class.getAnnotation(Audited.class).level()); }
    }
}
