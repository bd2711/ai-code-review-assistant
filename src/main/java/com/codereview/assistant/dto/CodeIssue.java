package com.codereview.assistant.dto;

/**
 * Represents a single issue identified during code review.
 */
public record CodeIssue(
        String severity,
        String title,
        String explanation,
        String lineHint
) {
}
