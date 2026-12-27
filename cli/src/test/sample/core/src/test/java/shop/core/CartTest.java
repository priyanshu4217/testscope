package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class CartTest {
    @Test void tenItemsFit() { assertTrue(new Cart().fits(10)); }
}
