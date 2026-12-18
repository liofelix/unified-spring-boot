package com.unified.unifiedspringboot.authentication.handler;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class SecurityErrorHandler {

    public static final String UNAVAILABLE_CODE = "revocation_unavailable";
    public static final String UNAVAILABLE_MESSAGE = "Token revocation service is unavailable.";

    private final ObjectMapper mapper;

    SecurityErrorHandler(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void unauthorized(HttpServletResponse response, AuthenticationException exception) throws IOException {
        if (exception instanceof OAuth2AuthenticationException oauth
                && UNAVAILABLE_CODE.equals(oauth.getError().getErrorCode())) {
            write(response, HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE_MESSAGE);
            return;
        }
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, "A valid access token is required.");
    }

    public void forbidden(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.FORBIDDEN, "You do not have permission to access this resource.");
    }

    private void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detail));
    }

}
