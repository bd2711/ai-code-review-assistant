package com.codereview.assistant.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when communicating with or parsing responses from the Gemini API fails.
 */
public class AiServiceException extends RuntimeException {

    private final HttpStatus status;

    public AiServiceException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public AiServiceException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
