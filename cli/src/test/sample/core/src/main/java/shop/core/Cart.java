package shop.core;

public class Cart {
    public boolean fits(int items) {
        return items <= Limits.MAX_ITEMS;
    }
}
