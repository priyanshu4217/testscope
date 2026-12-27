package shop.core;

public class PaymentService {
    public int charge(int cents, String method) {
        return cents + FeeTable.FEES.get(method);
    }
}
