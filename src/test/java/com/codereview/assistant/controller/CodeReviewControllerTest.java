package com.codereview.assistant.controller;

import com.codereview.assistant.dto.CodeIssue;
import com.codereview.assistant.dto.CodeReviewResponse;
import com.codereview.assistant.dto.JUnitTestSuggestion;
import com.codereview.assistant.exception.AiServiceException;
import com.codereview.assistant.exception.GlobalExceptionHandler;
import com.codereview.assistant.service.CodeReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CodeReviewController.class)
@Import(GlobalExceptionHandler.class)
class CodeReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CodeReviewService codeReviewService;

    @Test
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void reviewEndpointReturnsStructuredResponseForValidCode() throws Exception {
        CodeReviewResponse mockResponse = new CodeReviewResponse(
                "Finds maximum element in an array.",
                List.of(new CodeIssue("HIGH", "Incorrect max initialization", "Initializing max to 0 fails for negative arrays.", "int max = 0;")),
                List.of("Null or empty array"),
                "O(n)",
                "O(1)",
                List.of("Initialize max to nums[0] after checking for null/empty array."),
                "public int findMax(int[] nums) { /* fixed */ return 0; }",
                List.of(new JUnitTestSuggestion("handlesNegativeNumbers", "All negative values", "Returns -1", "@Test void handlesNegativeNumbers() {}")),
                "gemini-3.8-flash",
                CodeReviewResponse.DEFAULT_DISCLAIMER
        );

        when(codeReviewService.reviewCode(anyString())).thenReturn(mockResponse);

        String requestJson = """
                {
                  "code": "public int findMax(int[] nums) { int max = 0; return max; }"
                }
                """;

        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Finds maximum element in an array."))
                .andExpect(jsonPath("$.issues[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.timeComplexity").value("O(n)"))
                .andExpect(jsonPath("$.modelUsed").value("gemini-3.8-flash"))
                .andExpect(jsonPath("$.junitTests[0].testName").value("handlesNegativeNumbers"));
    }

    @Test
    void reviewEndpointRejectsBlankCode() throws Exception {
        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Input validation failed."))
                .andExpect(jsonPath("$.details").isArray());

        verifyNoInteractions(codeReviewService);
    }

    @Test
    void reviewEndpointRejectsCodeShorterThanMinimum() throws Exception {
        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"int x=1;\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Input validation failed."));

        verifyNoInteractions(codeReviewService);
    }

    @Test
    void reviewEndpointRejectsCodeExceedingMaxLength() throws Exception {
        String oversized = "a".repeat(15001);
        String payload = "{\"code\":\"" + oversized + "\"}";

        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Input validation failed."));

        verifyNoInteractions(codeReviewService);
    }

    @Test
    void reviewEndpointRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed JSON request body."));

        verifyNoInteractions(codeReviewService);
    }

    @Test
    void reviewEndpointPropagatesAiServiceExceptionStatus() throws Exception {
        when(codeReviewService.reviewCode(anyString()))
                .thenThrow(new AiServiceException("Gemini API request timed out.", HttpStatus.GATEWAY_TIMEOUT));

        mockMvc.perform(post("/api/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"public class Demo { int x = 1; }\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.status").value(504))
                .andExpect(jsonPath("$.message").value("Gemini API request timed out."));
    }
}
