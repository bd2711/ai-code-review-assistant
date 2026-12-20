package com.codereview.assistant.service;

import com.codereview.assistant.dto.CodeReviewResponse;
import com.codereview.assistant.exception.AiServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CodeReviewServiceTest {

    @Mock
    private GeminiApiClient geminiApiClient;

    @InjectMocks
    private CodeReviewService codeReviewService;

    @Test
    void reviewCodeTrimsInputAndDelegatesToGeminiClient() {
        String rawCode = "   public class Test { int a = 1; }   ";
        String trimmedCode = "public class Test { int a = 1; }";
        CodeReviewResponse expected = new CodeReviewResponse(
                "Simple class with a field.",
                List.of(),
                List.of(),
                "O(1)",
                "O(1)",
                List.of(),
                trimmedCode,
                List.of(),
                "gemini-3.8-flash",
                CodeReviewResponse.DEFAULT_DISCLAIMER
        );

        when(geminiApiClient.requestReview(trimmedCode)).thenReturn(expected);

        CodeReviewResponse actual = codeReviewService.reviewCode(rawCode);

        assertSame(expected, actual);
        verify(geminiApiClient).requestReview(trimmedCode);
    }

    @Test
    void reviewCodePropagatesAiServiceException() {
        when(geminiApiClient.requestReview("public class Demo {}"))
                .thenThrow(new AiServiceException("API unavailable", HttpStatus.BAD_GATEWAY));

        AiServiceException thrown = assertThrows(
                AiServiceException.class,
                () -> codeReviewService.reviewCode("public class Demo {}")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, thrown.getStatus());
        assertEquals("API unavailable", thrown.getMessage());
    }
}
