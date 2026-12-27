package shop.core;

public class ReportLoader {
    @SuppressWarnings("unchecked")
    public String run(String name) throws ReflectiveOperationException {
        var type = Class.forName("shop.core." + name);
        return ((java.util.function.Supplier<String>) type.getDeclaredConstructor().newInstance()).get();
    }
}
