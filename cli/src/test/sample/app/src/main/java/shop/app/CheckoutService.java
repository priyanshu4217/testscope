package shop.app;

import shop.core.PaymentService;

public class CheckoutService {
    public int checkout(int... prices) {
        return new PaymentService().charge(java.util.Arrays.stream(prices).sum(), "card");
    }
}
