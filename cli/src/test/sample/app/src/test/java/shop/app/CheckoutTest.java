package shop.app;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class CheckoutTest {
    @Test void sumsAndCharges() { assertEquals(330, new CheckoutService().checkout(100, 200)); }
}
