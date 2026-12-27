package shop.app;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

/** Extends another test, so its JVM loads both. */
class BigCheckoutTest extends CheckoutTest {
    @Test void greets() { assertEquals("Hello Asha", new Greeting().text("Asha")); }
}
