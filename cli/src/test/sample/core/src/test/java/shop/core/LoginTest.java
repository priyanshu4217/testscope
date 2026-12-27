package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class LoginTest {
    @Test void acceptsFourDigitPin() { assertTrue(new LoginService().login("asha", "1234")); }
}
