package shop.core;

public class LoginService {
    public boolean login(String user, String pin) {
        return !user.isBlank() && pin.length() == 4;
    }
}
