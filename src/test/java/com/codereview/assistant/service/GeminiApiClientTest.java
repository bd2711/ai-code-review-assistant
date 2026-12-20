package com.codereview.assistant.service;

import com.codereview.assistant.config.GeminiProperties;
import com.codereview.assistant.dto.CodeReviewResponse;
import com.codereview.assistant.exception.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiApiClientTest {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String MODEL = "gemini-3.8-flash";
    private static final String ENDPOINT = BASE_URL + "/models/" + MODEL + ":generateContent";

    private ObjectMapper objectMapper;
    private PromptBuilder promptBuilder;
    private RestClient.Builder restClientBuilder;
    private MockRestServiceServer mockServer;
    private GeminiApiClient client;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        promptBuilder = new PromptBuilder();
        restClientBuilder = RestClient.builder().baseUrl(BASE_URL);
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();

        GeminiProperties properties = new GeminiProperties("test-api-key", MODEL, BASE_URL, 10, 45);
        client = new GeminiApiClient(restClientBuilder.build(), properties, promptBuilder, objectMapper);
    }

    @Test
    void throwsServiceUnavailableWhenApiKeyIsMissing() {
        GeminiProperties missingKeyProps = new GeminiProperties("", MODEL, BASE_URL, 10, 45);
        GeminiApiClient noKeyClient = new GeminiApiClient(
                RestClient.builder().baseUrl(BASE_URL).build(),
                missingKeyProps,
                promptBuilder,
                objectMapper
        );

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> noKeyClient.requestReview("public class A {}")
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("GEMINI_API_KEY"));
    }

    @Test
    void parsesValidStructuredGeminiResponse() {
        String innerJson = """
                {
                  "summary": "Computes sum of array elements.",
                  "issues": [
                    {
                      "severity": "medium",
                      "title": "Potential integer overflow",
                      "explanation": "Summing large ints may overflow 32-bit int.",
                      "lineHint": "int sum = 0;"
                    }
                  ],
                  "missingEdgeCases": ["Null array input"],
                  "timeComplexity": "O(n)",
                  "spaceComplexity": "O(1)",
                  "improvements": ["Use long for accumulator and validate null input."],
                  "correctedCode": "public long sum(int[] nums) { return 0L; }",
                  "junitTests": [
                    {
                      "testName": "throwsOnNullArray",
                      "scenario": "Pass null array",
                      "expectedResult": "IllegalArgumentException",
                      "testCode": "@Test void throwsOnNullArray() {}"
                    }
                  ]
                }
                """;

        String geminiEnvelope = wrapCandidateText(innerJson);

        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-api-key"))
                .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        CodeReviewResponse response = client.requestReview("public int sum(int[] nums) { return 0; }");

        mockServer.verify();
        assertEquals("Computes sum of array elements.", response.summary());
        assertEquals(1, response.issues().size());
        assertEquals("MEDIUM", response.issues().get(0).severity());
        assertEquals("O(n)", response.timeComplexity());
        assertEquals(MODEL, response.modelUsed());
        assertEquals(CodeReviewResponse.DEFAULT_DISCLAIMER, response.disclaimer());
    }

    @Test
    void throwsBadGatewayWhenGeminiReturnsInvalidJsonPayload() {
        String geminiEnvelope = wrapCandidateText("not-valid-json");

        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.requestReview("public class Demo {}")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
    }

    @Test
    void throwsBadGatewayWhenCandidatesArrayIsEmpty() {
        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"candidates\":[]}", MediaType.APPLICATION_JSON));

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.requestReview("public class Demo {}")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
    }

    @Test
    void mapsRateLimitToTooManyRequests() {
        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.requestReview("public class Demo {}")
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
    }

    @Test
    void mapsTimeoutExceptionToGatewayTimeout() {
        mockServer.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.requestReview("public class Demo {}")
        );

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
    }

    private String wrapCandidateText(String text) {
        try {
            String escaped = objectMapper.writeValueAsString(text);
            return """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              { "text": %s }
                            ]
                          }
                        }
                      ]
                    }
                    """.formatted(escaped);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
