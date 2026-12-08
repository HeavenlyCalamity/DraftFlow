package com.draftflow.app.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Validates the shared worker secret header on pull-queue endpoints.
 */
@Component
public class WorkerAuthInterceptor implements HandlerInterceptor {

    public static final String HEADER_WORKER_SECRET = "X-Worker-Secret";

    private final DraftFlowProperties properties;

    public WorkerAuthInterceptor(DraftFlowProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String expected = properties.getWorker().getSecret();
        String provided = request.getHeader(HEADER_WORKER_SECRET);

        if (expected == null || expected.isBlank() || provided == null) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Missing worker authentication");
            return false;
        }

        boolean matches = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Invalid worker secret");
            return false;
        }
        return true;
    }
}
