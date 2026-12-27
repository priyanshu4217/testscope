package shop.wired;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

/** Spring finds its components by searching the classpath. */
class ContextTest {
    @Test void hasOneClock() {
        try (var spring = new org.springframework.context.annotation.AnnotationConfigApplicationContext(Config.class)) {
            assertEquals(1, spring.getBeansOfType(Clock.class).size());
        }
    }
}
