package shop.wired;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class PricesTest {
    @Test void coffee() { assertEquals(250, new Prices().coffee()); }
}
