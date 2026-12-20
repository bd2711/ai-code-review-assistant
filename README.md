# AI Code Review Assistant

A full-stack Java 17 and Spring Boot 3 application that analyses Java source code using the **Google Gemini API** and returns structured, actionable code review feedback—including bug detection, missing edge cases, Big-O complexity estimates, readability improvements, suggested corrected code, and JUnit 5 test cases.

> **Disclaimer:** All AI-generated findings, corrected code snippets, and JUnit test suggestions are presented for **developer verification** and are never executed on the server.

---

## Features

- **Structured Java Code Review:** Analyses submitted Java code for logical bugs, off-by-one errors, null pointer risks, integer overflow, incorrect string comparisons, and unnecessary nested loops.
- **Severity-Tagged Issues:** Categorizes findings into `HIGH`, `MEDIUM`, `LOW`, and `INFO` with line/method hints and clear explanations.
- **Complexity Estimation:** Estimates time and space complexity (Big-O) where reasonably inferable and acknowledges uncertainty when external context is missing.
- **Actionable Fixes & JUnit 5 Suggestions:** Generates suggested corrected Java code and JUnit 5 test cases with expected results, each with one-click copy buttons.
- **Prompt-Injection & Security Guardrails:** Treats submitted code strictly as untrusted data, keeps `GEMINI_API_KEY` exclusively on the backend, and never executes submitted or generated code.
- **Single-Application Deployment:** Serves the HTML5/CSS3/vanilla JavaScript frontend directly from Spring Boot's static resources.

---

## Technology Stack

| Layer | Technology |
|-------|------------|
| Language | Java 17 |
| Backend Framework | Spring Boot 3.4.13 (`spring-boot-starter-web`, `spring-boot-starter-validation`) |
| HTTP Client & JSON | Spring `RestClient`, Jackson |
| Frontend | HTML5, CSS3, Vanilla JavaScript |
| AI Integration | Google Gemini REST API (`gemini-3.5-flash-lite`, configurable) |
| Testing | JUnit 5, Mockito, Spring MockMvc, `MockRestServiceServer` |
| Build Tool | Maven (with included Maven Wrapper `mvnw` / `mvnw.cmd`) |

---

## Architecture

```
+-----------------------+       POST /api/review        +--------------------------+
|   Browser Frontend    | ----------------------------> |  CodeReviewController    |
| (HTML / CSS / JS)     | <---------------------------- |  (@Valid Request DTO)    |
+-----------------------+      JSON ReviewResponse      +--------------------------+
                                                                     |
                                                                     v
                                                        +--------------------------+
                                                        |    CodeReviewService     |
                                                        +--------------------------+
                                                                     |
                                                                     v
+-----------------------+   POST :generateContent       +--------------------------+
|  Google Gemini API    | <---------------------------- |     GeminiApiClient      |
|  (x-goog-api-key +    | ----------------------------> |  (RestClient + Jackson   |
|   responseJsonSchema) |   Structured JSON Candidate   |   + PromptBuilder)         |
+-----------------------+                               +--------------------------+
```

### Request–Response Workflow

1. The user pastes Java code (10–15,000 characters) into the frontend editor and clicks **Review Code**.
2. `app.js` sends a `POST /api/review` JSON request (`{ "code": "..." }`) to the Spring Boot backend.
3. `CodeReviewController` validates the request using Jakarta Bean Validation (`@NotBlank`, `@Size`). Invalid requests return `400 Bad Request` via `GlobalExceptionHandler`.
4. `CodeReviewService` normalizes the input and delegates to `GeminiApiClient`.
5. `GeminiApiClient` builds a `generateContent` request using `PromptBuilder` (system instructions, `<java_source_code>` delimiters, and `generationConfig.responseJsonSchema` with `responseMimeType: "application/json"`), attaches the `x-goog-api-key` header, and calls Gemini via `RestClient` with configured connect/read timeouts.
6. `GeminiApiClient` parses and validates the structured JSON response, normalizes severity levels and lists, attaches a verification disclaimer, and returns `CodeReviewResponse`.
7. The frontend safely renders all fields using DOM `textContent` (preventing XSS).

---

## Prerequisites

- **Java 17** or higher (`java -version`)
- **Google Gemini API Key** (from Google AI Studio)
- **Git** (optional, for cloning)

*(Maven is not required to be installed globally because the Maven Wrapper `mvnw` / `mvnw.cmd` is included.)*

---

## Setup & Running Locally

### 1. Clone the repository

```bash
git clone https://github.com/bd2711/ai-code-review-assistant.git
cd ai-code-review-assistant
```

### 2. Configure the Gemini API Key

Set the `GEMINI_API_KEY` environment variable (never hardcode it in `application.properties`):

**Windows (PowerShell):**
```powershell
$env:GEMINI_API_KEY="your-gemini-api-key-here"
```

**macOS / Linux (Bash/Zsh):**
```bash
export GEMINI_API_KEY="your-gemini-api-key-here"
```

*(Optional)* Override the default Gemini model (`gemini-3.5-flash-lite`) if needed:
```powershell
$env:GEMINI_MODEL="gemini-3.8-flash"
```

### 3. Run Tests

```powershell
.\mvnw.cmd test
```

*(On macOS/Linux, use `./mvnw test`.)*

### 4. Start the Application

```powershell
.\mvnw.cmd spring-boot:run
```

Open your browser and navigate to:
**http://localhost:8080**

---

## REST API Documentation

### `POST /api/review`

Analyses submitted Java source code and returns a structured code review.

**Request Body:**
```json
{
  "code": "public class MaxFinder {\n    public static int findMax(int[] nums) {\n        int max = 0;\n        for (int i = 0; i <= nums.length; i++) {\n            if (nums[i] > max) max = nums[i];\n        }\n        return max;\n    }\n}"
}
```

**Success Response (`200 OK`):**
```json
{
  "summary": "Finds the maximum integer in an array, but contains initialization, boundary, and null-safety bugs.",
  "issues": [
    {
      "severity": "HIGH",
      "title": "Off-by-one loop condition",
      "explanation": "Using i <= nums.length accesses nums[nums.length], throwing ArrayIndexOutOfBoundsException.",
      "lineHint": "for (int i = 0; i <= nums.length; i++)"
    }
  ],
  "missingEdgeCases": [
    "Null array input",
    "Empty array input",
    "Array containing only negative numbers"
  ],
  "timeComplexity": "O(n)",
  "spaceComplexity": "O(1)",
  "improvements": [
    "Validate that nums is non-null and non-empty before indexing.",
    "Initialize max to nums[0] instead of 0."
  ],
  "correctedCode": "public class MaxFinder { ... }",
  "junitTests": [
    {
      "testName": "findMaxWithNegativeNumbers",
      "scenario": "Array with all negative values {-5, -2, -10}",
      "expectedResult": "Returns -2",
      "testCode": "@Test void findMaxWithNegativeNumbers() { ... }"
    }
  ],
  "modelUsed": "gemini-3.8-flash",
  "disclaimer": "AI-generated suggestions require developer verification. Review all logic and tests before applying."
}
```

**Validation Error (`400 Bad Request`):**
```json
{
  "timestamp": "2026-12-20T15:50:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Input validation failed.",
  "details": [
    "code: Java source code must not be blank."
  ]
}
```

### `GET /api/health`

Returns `{ "status": "UP" }`.

---

## Screenshots

### Live AI Code Review Analysis (`gemini-3.5-flash-lite`)
![AI Code Review Assistant Live Review](docs/screenshots/app-live-review.png)

### Code Editor & Example Loaded
![AI Code Review Assistant Editor](docs/screenshots/app-editor-loaded.png)

### Validation & Backend Error Handling (without `GEMINI_API_KEY`)
![AI Code Review Assistant Error Handling](docs/screenshots/app-ui.png)

---

## Testing & AI Evaluation

- **Automated Tests (15 tests, no API key required):**
  - `CodeReviewControllerTest`: `@WebMvcTest` covering valid requests, blank/short/oversized input validation, malformed JSON, and `AiServiceException` HTTP status mapping.
  - `CodeReviewServiceTest`: Unit tests with Mockito verifying input normalization and error propagation.
  - `GeminiApiClientTest`: `MockRestServiceServer` tests verifying Gemini REST request headers/URL, structured JSON parsing, missing API key (`503`), malformed AI output (`502`), rate limiting (`429`), and read timeouts (`504`).
- **AI Evaluation Dataset:**
  - See [`evaluation/EVALUATION_DATASET.md`](evaluation/EVALUATION_DATASET.md) for 12 Java code samples covering max-init bugs, off-by-one errors, NPE risks, integer overflow, `==` string comparison, infinite loops, nested loops, prompt injection, and clean control examples.

---

## Known Limitations

- **LLM Hallucination Risk:** Although structured output (`responseJsonSchema`) enforces the JSON shape, the model can still misinterpret complex business logic or miss subtle concurrency bugs. Developer verification is always required.
- **No Static Compilation or Execution:** Submitted code and AI-suggested tests are not compiled or executed on the server, so syntax or import mismatches in generated tests must be checked in an IDE.
- **Snippet Size Limit:** Input is capped at 15,000 characters to keep latency and token usage predictable.

## Future Improvements

- Support multi-file or Git diff review.
- Add optional focus modes (e.g., Security, Performance, Readability).
- Integrate rate limiting per IP for public deployments.
