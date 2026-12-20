package com.codereview.assistant.controller;

import com.codereview.assistant.dto.CodeReviewRequest;
import com.codereview.assistant.dto.CodeReviewResponse;
import com.codereview.assistant.service.CodeReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST controller exposing the AI code review endpoint.
 */
@RestController
@RequestMapping("/api")
public class CodeReviewController {

    private final CodeReviewService codeReviewService;

    public CodeReviewController(CodeReviewService codeReviewService) {
        this.codeReviewService = codeReviewService;
    }

    @PostMapping("/review")
    public ResponseEntity<CodeReviewResponse> reviewJavaCode(@Valid @RequestBody CodeReviewRequest request) {
        CodeReviewResponse response = codeReviewService.reviewCode(request.code());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }
}
