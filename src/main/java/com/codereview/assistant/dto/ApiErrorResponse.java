package com.codereview.assistant.dto;

import java.time.Instant;
import java.util.List;

/**
 * Consistent JSON error payload returned by {@link com.codereview.assistant.exception.GlobalExceptionHandler}.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        List<String> details
) {
}
