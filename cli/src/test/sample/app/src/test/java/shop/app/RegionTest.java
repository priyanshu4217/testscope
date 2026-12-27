package shop.app;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

/** Depends on something outside the project, which TestScope can't see. */
class RegionTest {
    @Test void regionIsSupported() { assertNotEquals("moon", System.getenv("SHOP_REGION")); }
}
