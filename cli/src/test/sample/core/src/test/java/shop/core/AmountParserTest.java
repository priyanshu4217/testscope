package shop.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class AmountParserTest {
    @Test void rejectsLetters() { assertThrows(NumberFormatException.class, () -> AmountParser.parse("abc")); }
}
