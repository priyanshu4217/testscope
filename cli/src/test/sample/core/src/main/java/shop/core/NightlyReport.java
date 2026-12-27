package shop.core;

/** Only ever loaded by name. */
public class NightlyReport implements java.util.function.Supplier<String> {
    public String get() {
        return "ok";
    }
}
