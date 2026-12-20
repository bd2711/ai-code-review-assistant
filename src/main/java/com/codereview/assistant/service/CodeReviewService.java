package com.codereview.assistant.service;

import com.codereview.assistant.dto.CodeReviewResponse;
import org.springframework.stereotype.Service;

/**
 * Coordinates Java source code validation and delegates analysis to {@link GeminiApiClient}.
 */
@Service
public class CodeReviewService {

    private final GeminiApiClient geminiApiClient;

    public CodeReviewService(GeminiApiClient geminiApiClient) {
        this.geminiApiClient = geminiApiClient;
    }

    public CodeReviewResponse reviewCode(String rawJavaCode) {
        String normalizedCode = rawJavaCode == null ? "" : rawJavaCode.trim();
        return geminiApiClient.requestReview(normalizedCode);
    }
}
