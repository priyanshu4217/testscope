package shop.legacy;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class StampTest {
    @Test public void works() { assertEquals("PAID", new Stamp().text()); }
}
