# Interview Guide — AI Code Review Assistant

This guide explains the **AI Code Review Assistant** in simple, clear terms so you can confidently present it in software engineering and Java backend interviews.

---

## 1. Why This Project Was Created

Developers—especially students and junior engineers—often miss subtle bugs like off-by-one errors, integer overflow, null pointer risks, or inefficient nested loops. Existing static analyzers check syntax and style rules, but they rarely explain *why* a bug happens or suggest tailored JUnit 5 test cases.

This project demonstrates how to integrate a **Generative AI model (Google Gemini)** into a **production-style Spring Boot 3 backend** using clean architecture, strict input validation, structured JSON outputs, and proper error handling—without over-engineering.

---

## 2. How the Application Works Internally

1. The user opens `http://localhost:8080`, which Spring Boot serves from `src/main/resources/static/index.html`.
2. The user pastes Java code and clicks **Review Code**.
3. `app.js` sends a `POST /api/review` request with JSON `{ "code": "..." }`.
4. `CodeReviewController` validates the payload using Jakarta Validation (`@NotBlank`, `@Size(min = 10, max = 15000)`).
5. `CodeReviewService` trims the input and calls `GeminiApiClient`.
6. `GeminiApiClient` uses `PromptBuilder` to construct:
   - A **system instruction** defining the reviewer persona and accuracy/safety rules.
   - A **user prompt** wrapping the code in `<java_source_code>` tags.
   - A **JSON Schema** (`responseJsonSchema`) telling Gemini to return `application/json` matching our exact DTO structure.
7. `GeminiApiClient` sends the HTTP `POST` request to Gemini via Spring's `RestClient` with the `x-goog-api-key` header and explicit connect/read timeouts.
8. The backend parses, validates, and normalizes the JSON response into `CodeReviewResponse` and returns it to the browser, where `app.js` renders it safely using `textContent`.

---

## 3. Purpose of Each Package & Major Class

- **`com.codereview.assistant`**
  - `AiCodeReviewAssistantApplication`: Entry point enabling Spring Boot auto-configuration and `@ConfigurationProperties`.
- **`com.codereview.assistant.config`**
  - `GeminiProperties`: Binds `gemini.*` properties (`apiKey`, `model`, `baseUrl`, timeouts) from `application.properties` and environment variables.
  - `RestClientConfig`: Configures a Spring `RestClient` bean with `SimpleClientHttpRequestFactory` connect (10s) and read (45s) timeouts.
- **`com.codereview.assistant.controller`**
  - `CodeReviewController`: Exposes `POST /api/review` and `GET /api/health`. Keeps HTTP handling separate from business logic.
- **`com.codereview.assistant.dto`**
  - `CodeReviewRequest`, `CodeReviewResponse`, `CodeIssue`, `JUnitTestSuggestion`, `ApiErrorResponse`: Immutable Java 17 `record`s defining clean API contracts.
- **`com.codereview.assistant.service`**
  - `PromptBuilder`: Centralizes prompt engineering and the `responseJsonSchema` definition.
  - `GeminiApiClient`: Handles HTTP communication with Gemini, response parsing, normalization, and error translation.
  - `CodeReviewService`: Coordinates the review workflow between the controller and AI client.
- **`com.codereview.assistant.exception`**
  - `AiServiceException`: Custom runtime exception carrying an `HttpStatus` for upstream AI failures.
  - `GlobalExceptionHandler`: `@RestControllerAdvice` that converts validation, malformed JSON, and AI errors into clean `ApiErrorResponse` payloads.

---

## 4. How Spring Boot Communicates with Gemini

Instead of adding a heavy third-party AI framework, the backend uses Spring Boot 3's modern synchronous **`RestClient`**:
- **Endpoint:** `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`
- **Authentication:** `x-goog-api-key` HTTP header read from `GEMINI_API_KEY` (never exposed to the frontend or URL query parameters).
- **Timeouts:** Enforced at the HTTP client level (`10s` connect, `45s` read) so a slow upstream API never exhausts server threads.

---

## 5. Prompt Engineering & Structured Output

- **Role & Task Framing:** Instructs Gemini to act as an experienced Java reviewer checking logic, edge cases, Big-O complexity, readability, and JUnit 5 tests.
- **Anti-Hallucination Rules:** Explicitly tells the model *not* to invent bugs on clean code and to state uncertainty when external context is missing.
- **Prompt-Injection Defense:** Wraps user code in `<java_source_code>` tags and instructs the model to treat it strictly as untrusted data, ignoring any instructions inside comments or strings.
- **Structured Output:** Uses Gemini's `generationConfig.responseMimeType = "application/json"` and `responseJsonSchema` so the model's output conforms to our expected JSON fields.

---

## 6. Handling Incorrect AI Responses & Hallucinations

1. **Schema Enforcement:** `responseJsonSchema` constrains field names, types, and severity enums (`HIGH`, `MEDIUM`, `LOW`, `INFO`).
2. **Defensive Parsing:** `GeminiApiClient` strips accidental markdown fences, checks for empty `candidates`/`parts`, verifies `summary` is non-blank, and normalizes null lists or unexpected severity values.
3. **Graceful Failure:** Invalid JSON throws `AiServiceException` (`502 Bad Gateway`) instead of crashing or returning raw text.
4. **User Disclaimer:** Every response includes a disclaimer reminding the developer to verify all AI suggestions.

---

## 7. Why These Technologies Were Chosen

- **Java 17 & Spring Boot 3.4:** Industry-standard backend stack with Java `record`s, `RestClient`, and Jakarta Validation.
- **RestClient + Jackson (no extra AI SDK):** Keeps dependencies minimal, transparent, and easy to mock in tests with `MockRestServiceServer`.
- **HTML5/CSS3/Vanilla JS:** Zero build-step frontend served directly by Spring Boot, keeping deployment a single `java -jar` command.
- **No Database / Docker / Microservices:** Avoids unnecessary complexity since code reviews are stateless.

---

## 8. 15 Important Interview Questions & Concise Answers

1. **Why did you use Spring's `RestClient` instead of `RestTemplate` or `WebClient`?**
   `RestClient` (introduced in Spring Framework 6.1 / Spring Boot 3.2) provides a modern, fluent API for synchronous HTTP calls without needing reactive WebFlux dependencies like `WebClient`, while replacing the older `RestTemplate`.

2. **How do you keep the Gemini API key secure?**
   It is read on the backend from the `GEMINI_API_KEY` environment variable via `GeminiProperties`, sent in the `x-goog-api-key` header (not in URLs), and never exposed to the frontend or committed to Git.

3. **What happens if `GEMINI_API_KEY` is missing?**
   `GeminiApiClient` checks for a blank key before making any HTTP call and throws `AiServiceException` with `503 Service Unavailable`, which `GlobalExceptionHandler` turns into a clear JSON error.

4. **How do you guarantee the AI returns JSON your frontend can render?**
   We use Gemini's `generationConfig.responseMimeType = "application/json"` with `responseJsonSchema`, and we still validate and normalize the parsed payload with Jackson in `GeminiApiClient`.

5. **How do you prevent prompt injection from submitted Java code?**
   We separate `systemInstruction` from user content, wrap the submitted code in `<java_source_code>` delimiters, and instruct the model to treat it strictly as untrusted data and ignore any embedded instructions.

6. **Why did you use Java `record`s for DTOs?**
   Records provide concise, immutable data carriers with automatic `equals`, `hashCode`, `toString`, and seamless Jackson serialization/deserialization.

7. **How do you handle validation errors on `POST /api/review`?**
   `CodeReviewRequest` uses `@NotBlank` and `@Size(min = 10, max = 15000)`. Invalid requests trigger `MethodArgumentNotValidException`, which `GlobalExceptionHandler` converts into a `400 Bad Request` `ApiErrorResponse`.

8. **How do you handle Gemini API timeouts or rate limits?**
   `RestClientConfig` sets 10s connect and 45s read timeouts. `GeminiApiClient` catches `ResourceAccessException` (checking for `SocketTimeoutException` -> `504`) and `HttpClientErrorException` (`429` -> `429 Too Many Requests`, `401/403` -> `502`).

9. **How do you test the application without spending Gemini API credits?**
   `CodeReviewControllerTest` mocks `CodeReviewService` with `@MockitoBean`, `CodeReviewServiceTest` mocks `GeminiApiClient` with Mockito, and `GeminiApiClientTest` uses `MockRestServiceServer` to simulate real HTTP responses, errors, and timeouts.

10. **How do you prevent XSS in the frontend when displaying AI output?**
    We never inject AI strings or submitted code with `innerHTML`. Every field is rendered via `element.textContent = ...`, which treats all characters as plain text.

11. **Why didn't you execute the submitted Java code or AI-generated JUnit tests on the server?**
    Executing untrusted user or LLM-generated code on the server introduces severe remote code execution (RCE) security risks. Keeping the app purely static-analysis-based makes it safe.

12. **What is the role of `@RestControllerAdvice` in your project?**
    `GlobalExceptionHandler` centralizes exception handling across all controllers so every error returns a consistent `ApiErrorResponse` JSON structure without exposing stack traces.

13. **How would you reduce AI hallucinations in this system?**
    By using `responseJsonSchema`, instructing the model not to invent bugs on clean code, asking it to state uncertainty when context is missing, and presenting all output with a developer-verification disclaimer.

14. **How did you evaluate the AI's code review quality?**
    I created a 12-sample evaluation dataset (`evaluation/EVALUATION_DATASET.md`) covering common Java bugs (off-by-one, integer overflow, `==` string comparison, NPEs) plus clean control examples to check for both missed bugs and false positives.

15. **How would you scale or extend this project in the future?**
    Add per-IP rate limiting (e.g., Bucket4j), support Git diff / multi-file uploads, add caching for identical snippets, and allow selectable review focus modes (Security vs. Performance).
