package shop.app;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class GreetingTest {
    @Test void greets() { assertEquals("Hello Asha", new Greeting().text("Asha")); }
}
