package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class PaymentServiceTest {
    @Test void addsCardFee() { assertEquals(130, new PaymentService().charge(100, "card")); }
}
