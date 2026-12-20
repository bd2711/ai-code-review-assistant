package com.codereview.assistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /api/review}.
 */
public record CodeReviewRequest(
        @NotBlank(message = "Java source code must not be blank.")
        @Size(min = 10, max = 15000, message = "Java source code must be between 10 and 15,000 characters.")
        String code
) {
}
