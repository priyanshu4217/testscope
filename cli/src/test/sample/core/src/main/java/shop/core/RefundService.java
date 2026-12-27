package shop.core;

@Audited
public class RefundService {
    public int refund(int cents) {
        return -new PaymentService().charge(cents, "bank");
    }
}
