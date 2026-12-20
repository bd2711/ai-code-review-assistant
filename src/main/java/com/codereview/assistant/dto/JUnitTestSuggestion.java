package com.codereview.assistant.dto;

/**
 * Represents a suggested JUnit 5 test case with its expected outcome.
 */
public record JUnitTestSuggestion(
        String testName,
        String scenario,
        String expectedResult,
        String testCode
) {
}
