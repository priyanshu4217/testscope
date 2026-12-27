package shop.legacy;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class InvoiceTest {
    @Test public void works() { assertEquals(5, new Invoice().total("2", "3")); }
}
