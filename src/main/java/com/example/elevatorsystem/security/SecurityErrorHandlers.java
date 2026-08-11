package com.example.elevatorsystem.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Security rejections happen in the filter chain, before any controller, so
 * @RestControllerAdvice never sees them. These two handlers keep 401 and 403
 * responses in the same JSON shape as the rest of the API.
 */
@Component
public class SecurityErrorHandlers {

    @Component
    public static class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

        @Override
        public void commence(HttpServletRequest request,
                             HttpServletResponse response,
                             AuthenticationException authException) throws IOException {
            write(response, HttpStatus.UNAUTHORIZED, "Unauthorized",
                    "A valid bearer token is required", request.getRequestURI());
        }
    }

    @Component
    public static class JwtAccessDeniedHandler implements AccessDeniedHandler {

        @Override
        public void handle(HttpServletRequest request,
                           HttpServletResponse response,
                           AccessDeniedException accessDeniedException) throws IOException {
            write(response, HttpStatus.FORBIDDEN, "Forbidden",
                    "Your role does not permit this operation", request.getRequestURI());
        }
    }

    private static void write(HttpServletResponse response, HttpStatus status,
                              String error, String message, String path) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(String.format(
                "{\"status\":%d,\"error\":\"%s\",\"messages\":[\"%s\"],\"path\":\"%s\"}",
                status.value(), error, message, path));
    }
}
