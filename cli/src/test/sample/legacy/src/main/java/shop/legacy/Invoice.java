package shop.legacy;

import shop.core.AmountParser;

public class Invoice {
    public int total(String a, String b) {
        return AmountParser.parse(a) + AmountParser.parse(b);
    }
}
