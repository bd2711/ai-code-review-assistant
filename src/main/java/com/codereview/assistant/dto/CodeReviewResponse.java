package com.codereview.assistant.dto;

import java.util.List;

/**
 * Structured code review response returned to the client.
 */
public record CodeReviewResponse(
        String summary,
        List<CodeIssue> issues,
        List<String> missingEdgeCases,
        String timeComplexity,
        String spaceComplexity,
        List<String> improvements,
        String correctedCode,
        List<JUnitTestSuggestion> junitTests,
        String modelUsed,
        String disclaimer
) {
    public static final String DEFAULT_DISCLAIMER =
            "AI-generated suggestions require developer verification. Review all logic and tests before applying.";
}
