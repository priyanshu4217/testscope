package testscope.server;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Refuses uploads without the right token, before the request body is read. Reading needs no token. */
@Configuration
class UploadToken implements WebMvcConfigurer, HandlerInterceptor {
    private final byte[] expected;

    UploadToken(@Value("${testscope.token}") String token) {
        this.expected = token.isBlank() ? null : bytes("Bearer " + token.strip());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getMethod().equals("GET") || request.getMethod().equals("HEAD")) return true;
        String given = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (expected != null && given != null && MessageDigest.isEqual(expected, bytes(given))) return true;
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return false;
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
