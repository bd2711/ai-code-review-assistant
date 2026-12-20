package com.codereview.assistant.service;

import com.codereview.assistant.config.GeminiProperties;
import com.codereview.assistant.dto.CodeIssue;
import com.codereview.assistant.dto.CodeReviewResponse;
import com.codereview.assistant.dto.JUnitTestSuggestion;
import com.codereview.assistant.exception.AiServiceException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HTTP client for the Google Gemini {@code generateContent} REST API using Spring's {@link RestClient}.
 */
@Component
public class GeminiApiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiApiClient.class);
    private static final Set<String> ALLOWED_SEVERITIES = Set.of("HIGH", "MEDIUM", "LOW", "INFO");

    private final RestClient restClient;
    private final GeminiProperties properties;
    private final PromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public GeminiApiClient(
            RestClient geminiRestClient,
            GeminiProperties properties,
            PromptBuilder promptBuilder,
            ObjectMapper objectMapper
    ) {
        this.restClient = geminiRestClient;
        this.properties = properties;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    public CodeReviewResponse requestReview(String javaSourceCode) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new AiServiceException(
                    "GEMINI_API_KEY is not configured on the server. Set the GEMINI_API_KEY environment variable and restart.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        Map<String, Object> requestBody = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", promptBuilder.buildSystemInstruction()))
                ),
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(Map.of("text", promptBuilder.buildUserPrompt(javaSourceCode)))
                        )
                ),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseJsonSchema", promptBuilder.buildResponseJsonSchema()
                )
        );

        String rawResponse;
        try {
            rawResponse = restClient.post()
                    .uri("/models/{model}:generateContent", properties.model())
                    .header("x-goog-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);
        } catch (HttpClientErrorException ex) {
            log.warn("Gemini API client error: status={}", ex.getStatusCode());
            if (ex.getStatusCode().value() == 429) {
                throw new AiServiceException(
                        "Gemini API rate limit reached. Please wait a moment and try again.",
                        HttpStatus.TOO_MANY_REQUESTS,
                        ex
                );
            }
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new AiServiceException(
                        "Gemini API authentication failed. Verify the server's GEMINI_API_KEY configuration.",
                        HttpStatus.BAD_GATEWAY,
                        ex
                );
            }
            throw new AiServiceException(
                    "Gemini API rejected the request (HTTP " + ex.getStatusCode().value() + ").",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        } catch (HttpServerErrorException ex) {
            log.warn("Gemini API server error: status={}", ex.getStatusCode());
            throw new AiServiceException(
                    "Gemini API is temporarily unavailable (HTTP " + ex.getStatusCode().value() + "). Please try again.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        } catch (ResourceAccessException ex) {
            log.warn("Gemini API network/timeout error: {}", ex.getMessage());
            if (hasTimeoutCause(ex)) {
                throw new AiServiceException(
                        "Gemini API request timed out. Please try again with a smaller snippet or later.",
                        HttpStatus.GATEWAY_TIMEOUT,
                        ex
                );
            }
            throw new AiServiceException(
                    "Unable to reach the Gemini API service.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        } catch (RestClientException ex) {
            log.warn("Gemini API RestClient error: {}", ex.getMessage());
            if (hasTimeoutCause(ex)) {
                throw new AiServiceException(
                        "Gemini API request timed out. Please try again with a smaller snippet or later.",
                        HttpStatus.GATEWAY_TIMEOUT,
                        ex
                );
            }
            throw new AiServiceException(
                    "Failed to communicate with the Gemini API service.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }

        return parseGeminiResponse(rawResponse);
    }

    private CodeReviewResponse parseGeminiResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new AiServiceException("Received an empty response from the AI service.", HttpStatus.BAD_GATEWAY);
        }

        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new AiServiceException("AI service returned no review candidates.", HttpStatus.BAD_GATEWAY);
            }

            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (!parts.isArray() || parts.isEmpty()) {
                throw new AiServiceException("AI service response did not contain any content parts.", HttpStatus.BAD_GATEWAY);
            }

            StringBuilder textBuilder = new StringBuilder();
            for (JsonNode part : parts) {
                String text = part.path("text").asText("");
                if (!text.isBlank()) {
                    textBuilder.append(text);
                }
            }

            String jsonPayload = stripMarkdownFences(textBuilder.toString().trim());
            if (jsonPayload.isBlank()) {
                throw new AiServiceException("AI service returned blank review content.", HttpStatus.BAD_GATEWAY);
            }

            GeminiStructuredPayload parsed = objectMapper.readValue(jsonPayload, GeminiStructuredPayload.class);
            if (parsed.summary() == null || parsed.summary().isBlank()) {
                throw new AiServiceException("AI service response is missing a code summary.", HttpStatus.BAD_GATEWAY);
            }

            return normalizeResponse(parsed);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to parse Gemini JSON response", ex);
            throw new AiServiceException(
                    "Received an invalid or unparseable JSON response from the AI service.",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    private CodeReviewResponse normalizeResponse(GeminiStructuredPayload parsed) {
        List<CodeIssue> normalizedIssues = (parsed.issues() == null ? List.<CodeIssue>of() : parsed.issues())
                .stream()
                .filter(issue -> issue != null && issue.title() != null && !issue.title().isBlank())
                .map(issue -> new CodeIssue(
                        normalizeSeverity(issue.severity()),
                        issue.title().trim(),
                        defaultIfBlank(issue.explanation(), "No additional explanation provided."),
                        defaultIfBlank(issue.lineHint(), "General")
                ))
                .toList();

        List<String> normalizedEdgeCases = normalizeStringList(parsed.missingEdgeCases());
        List<String> normalizedImprovements = normalizeStringList(parsed.improvements());

        List<JUnitTestSuggestion> normalizedTests = (parsed.junitTests() == null ? List.<JUnitTestSuggestion>of() : parsed.junitTests())
                .stream()
                .filter(test -> test != null && test.testName() != null && !test.testName().isBlank())
                .map(test -> new JUnitTestSuggestion(
                        test.testName().trim(),
                        defaultIfBlank(test.scenario(), "Verify expected behavior."),
                        defaultIfBlank(test.expectedResult(), "Passes assertion."),
                        defaultIfBlank(test.testCode(), "// Test code not provided.")
                ))
                .toList();

        return new CodeReviewResponse(
                parsed.summary().trim(),
                normalizedIssues,
                normalizedEdgeCases,
                defaultIfBlank(parsed.timeComplexity(), "Unable to determine reliably from the provided snippet."),
                defaultIfBlank(parsed.spaceComplexity(), "Unable to determine reliably from the provided snippet."),
                normalizedImprovements,
                parsed.correctedCode() == null ? "" : parsed.correctedCode().trim(),
                normalizedTests,
                properties.model(),
                CodeReviewResponse.DEFAULT_DISCLAIMER
        );
    }

    private String normalizeSeverity(String severity) {
        if (severity == null) {
            return "INFO";
        }
        String upper = severity.trim().toUpperCase();
        return ALLOWED_SEVERITIES.contains(upper) ? upper : "INFO";
    }

    private List<String> normalizeStringList(List<String> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .toList();
    }

    private String defaultIfBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private String stripMarkdownFences(String text) {
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return text.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return text;
    }

    private boolean hasTimeoutCause(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private record GeminiStructuredPayload(
            String summary,
            List<CodeIssue> issues,
            List<String> missingEdgeCases,
            String timeComplexity,
            String spaceComplexity,
            List<String> improvements,
            String correctedCode,
            List<JUnitTestSuggestion> junitTests
    ) {
    }
}
