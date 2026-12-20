const MAX_CODE_LENGTH = 15000;
const MIN_CODE_LENGTH = 10;

const EXAMPLE_SNIPPETS = [
    `public class ArrayUtils {
    // Finds the largest integer in an array
    public static int findMax(int[] nums) {
        int max = 0;
        for (int i = 0; i <= nums.length; i++) {
            if (nums[i] > max) {
                max = nums[i];
            }
        }
        return max;
    }
}`,
    `public class AuthHelper {
    public boolean isAdminUser(String role) {
        if (role == "ADMIN") {
            return true;
        }
        return false;
    }

    public int average(int a, int b) {
        return (a + b) / 2;
    }
}`,
    `public class DuplicateFinder {
    public boolean hasDuplicate(int[] nums) {
        for (int i = 0; i < nums.length; i++) {
            for (int j = 0; j < nums.length; j++) {
                if (i != j && nums[i] == nums[j]) {
                    return true;
                }
            }
        }
        return false;
    }
}`
];

let exampleIndex = 0;
let lastCorrectedCode = "";
let lastCombinedTests = "";

const codeInput = document.getElementById("code-input");
const charCount = document.getElementById("char-count");
const errorBanner = document.getElementById("error-banner");
const reviewBtn = document.getElementById("review-btn");
const reviewBtnText = document.getElementById("review-btn-text");
const clearBtn = document.getElementById("clear-btn");
const loadExampleBtn = document.getElementById("load-example-btn");

const loadingState = document.getElementById("loading-state");
const emptyState = document.getElementById("empty-state");
const resultsContent = document.getElementById("results-content");
const modelBadge = document.getElementById("model-badge");
const disclaimerBanner = document.getElementById("disclaimer-banner");

const summaryText = document.getElementById("summary-text");
const issuesCount = document.getElementById("issues-count");
const issuesList = document.getElementById("issues-list");
const timeComplexityText = document.getElementById("time-complexity-text");
const spaceComplexityText = document.getElementById("space-complexity-text");
const edgeCasesList = document.getElementById("edge-cases-list");
const improvementsList = document.getElementById("improvements-list");
const correctedCodeBlock = document.getElementById("corrected-code-block");
const junitTestsList = document.getElementById("junit-tests-list");

const copyCorrectedBtn = document.getElementById("copy-corrected-btn");
const copyTestsBtn = document.getElementById("copy-tests-btn");

function updateCharCount() {
    const len = codeInput.value.length;
    charCount.textContent = `${len.toLocaleString()} / ${MAX_CODE_LENGTH.toLocaleString()} chars`;
    charCount.classList.toggle("over-limit", len > MAX_CODE_LENGTH);
}

function showError(message, details = []) {
    errorBanner.textContent = "";
    const msgEl = document.createElement("div");
    msgEl.textContent = message;
    errorBanner.appendChild(msgEl);

    if (Array.isArray(details) && details.length > 0) {
        const ul = document.createElement("ul");
        ul.style.marginTop = "6px";
        ul.style.paddingLeft = "18px";
        details.forEach((detail) => {
            const li = document.createElement("li");
            li.textContent = detail;
            ul.appendChild(li);
        });
        errorBanner.appendChild(ul);
    }

    errorBanner.classList.remove("hidden");
}

function clearError() {
    errorBanner.classList.add("hidden");
    errorBanner.textContent = "";
}

function setLoading(isLoading) {
    reviewBtn.disabled = isLoading;
    clearBtn.disabled = isLoading;
    loadExampleBtn.disabled = isLoading;
    reviewBtnText.textContent = isLoading ? "Reviewing..." : "Review Code";

    if (isLoading) {
        emptyState.classList.add("hidden");
        resultsContent.classList.add("hidden");
        loadingState.classList.remove("hidden");
    } else {
        loadingState.classList.add("hidden");
    }
}

function renderBulletList(container, items, emptyMessage) {
    container.textContent = "";
    if (!Array.isArray(items) || items.length === 0) {
        const li = document.createElement("li");
        li.textContent = emptyMessage;
        li.className = "no-items";
        container.appendChild(li);
        return;
    }

    items.forEach((item) => {
        const li = document.createElement("li");
        li.textContent = item;
        container.appendChild(li);
    });
}

function renderIssues(issues) {
    issuesList.textContent = "";
    const safeIssues = Array.isArray(issues) ? issues : [];
    issuesCount.textContent = String(safeIssues.length);

    if (safeIssues.length === 0) {
        const empty = document.createElement("p");
        empty.className = "no-items";
        empty.textContent = "No bugs or significant issues were identified in this snippet.";
        issuesList.appendChild(empty);
        return;
    }

    safeIssues.forEach((issue) => {
        const card = document.createElement("div");
        card.className = "issue-item";

        const top = document.createElement("div");
        top.className = "issue-top";

        const severity = (issue.severity || "INFO").toUpperCase();
        const badge = document.createElement("span");
        badge.className = `severity-badge severity-${severity}`;
        badge.textContent = severity;

        const title = document.createElement("span");
        title.className = "issue-title";
        title.textContent = issue.title || "Issue";

        const hint = document.createElement("span");
        hint.className = "issue-hint";
        hint.textContent = issue.lineHint || "General";

        top.appendChild(badge);
        top.appendChild(title);
        top.appendChild(hint);

        const explanation = document.createElement("p");
        explanation.className = "issue-explanation";
        explanation.textContent = issue.explanation || "";

        card.appendChild(top);
        card.appendChild(explanation);
        issuesList.appendChild(card);
    });
}

function renderJUnitTests(tests) {
    junitTestsList.textContent = "";
    const safeTests = Array.isArray(tests) ? tests : [];

    if (safeTests.length === 0) {
        lastCombinedTests = "";
        const empty = document.createElement("p");
        empty.className = "no-items";
        empty.textContent = "No JUnit test suggestions were generated.";
        junitTestsList.appendChild(empty);
        return;
    }

    lastCombinedTests = safeTests
        .map((test) => test.testCode || "")
        .filter((code) => code.trim().length > 0)
        .join("\n\n");

    safeTests.forEach((test) => {
        const item = document.createElement("div");
        item.className = "test-item";

        const meta = document.createElement("div");
        meta.className = "test-meta";

        const name = document.createElement("div");
        name.className = "test-name";
        name.textContent = test.testName || "suggestedTest";

        const scenario = document.createElement("div");
        scenario.className = "test-detail";
        scenario.textContent = `Scenario: ${test.scenario || "N/A"}`;

        const expected = document.createElement("div");
        expected.className = "test-detail";
        expected.textContent = `Expected: ${test.expectedResult || "N/A"}`;

        meta.appendChild(name);
        meta.appendChild(scenario);
        meta.appendChild(expected);

        const pre = document.createElement("pre");
        pre.className = "code-block";
        const code = document.createElement("code");
        code.textContent = test.testCode || "";
        pre.appendChild(code);

        item.appendChild(meta);
        item.appendChild(pre);
        junitTestsList.appendChild(item);
    });
}

function renderReviewResult(data) {
    disclaimerBanner.textContent = data.disclaimer || "AI-generated suggestions require developer verification.";
    modelBadge.textContent = data.modelUsed ? `Model: ${data.modelUsed}` : "Gemini";
    modelBadge.classList.remove("hidden");

    summaryText.textContent = data.summary || "No summary provided.";
    renderIssues(data.issues);
    timeComplexityText.textContent = data.timeComplexity || "Not specified";
    spaceComplexityText.textContent = data.spaceComplexity || "Not specified";
    renderBulletList(edgeCasesList, data.missingEdgeCases, "No additional edge cases flagged.");
    renderBulletList(improvementsList, data.improvements, "No additional improvements suggested.");

    lastCorrectedCode = data.correctedCode || "";
    correctedCodeBlock.textContent = lastCorrectedCode || "// No code changes suggested.";
    renderJUnitTests(data.junitTests);

    emptyState.classList.add("hidden");
    resultsContent.classList.remove("hidden");
}

async function handleReviewSubmit() {
    clearError();
    const rawCode = codeInput.value;
    const trimmed = rawCode.trim();

    if (!trimmed) {
        showError("Please enter Java source code before requesting a review.");
        return;
    }
    if (trimmed.length < MIN_CODE_LENGTH) {
        showError(`Java source code must be at least ${MIN_CODE_LENGTH} characters long.`);
        return;
    }
    if (rawCode.length > MAX_CODE_LENGTH) {
        showError(`Java source code exceeds the ${MAX_CODE_LENGTH.toLocaleString()} character limit.`);
        return;
    }

    setLoading(true);
    try {
        const response = await fetch("/api/review", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ code: rawCode })
        });

        const payload = await response.json().catch(() => null);
        if (!response.ok) {
            const errMsg = payload?.message || `Request failed with status ${response.status}.`;
            showError(errMsg, payload?.details || []);
            if (resultsContent.classList.contains("hidden")) {
                emptyState.classList.remove("hidden");
            }
            return;
        }

        renderReviewResult(payload);
    } catch (err) {
        showError("Network error: Could not connect to the Spring Boot backend.");
        if (resultsContent.classList.contains("hidden")) {
            emptyState.classList.remove("hidden");
        }
    } finally {
        setLoading(false);
    }
}

async function copyTextWithFeedback(button, text, defaultLabel) {
    if (!text) {
        return;
    }
    try {
        await navigator.clipboard.writeText(text);
        button.textContent = "Copied!";
        setTimeout(() => {
            button.textContent = defaultLabel;
        }, 1600);
    } catch {
        showError("Clipboard access was blocked by the browser.");
    }
}

codeInput.addEventListener("input", () => {
    updateCharCount();
    clearError();
});

loadExampleBtn.addEventListener("click", () => {
    clearError();
    codeInput.value = EXAMPLE_SNIPPETS[exampleIndex];
    exampleIndex = (exampleIndex + 1) % EXAMPLE_SNIPPETS.length;
    updateCharCount();
});

clearBtn.addEventListener("click", () => {
    clearError();
    codeInput.value = "";
    updateCharCount();
    resultsContent.classList.add("hidden");
    modelBadge.classList.add("hidden");
    emptyState.classList.remove("hidden");
});

reviewBtn.addEventListener("click", handleReviewSubmit);

copyCorrectedBtn.addEventListener("click", () => {
    copyTextWithFeedback(copyCorrectedBtn, lastCorrectedCode, "Copy Code");
});

copyTestsBtn.addEventListener("click", () => {
    copyTextWithFeedback(copyTestsBtn, lastCombinedTests, "Copy JUnit Tests");
});

updateCharCount();
