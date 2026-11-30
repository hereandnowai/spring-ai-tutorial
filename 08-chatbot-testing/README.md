# Spring AI Tutorial, Episode 8 of 10: Test and Watch Your Java AI Chatbot (JUnit, AI Evaluators, Actuator + Micrometer)

**HERE AND NOW AI** · *AI is Good* · class handout

Episode 8 of 10 of **Spring AI for Java Developers** on the [HERE AND NOW AI YouTube channel](https://youtube.com/@hereandnow_ai).
This episode **continues the chatbot from episodes 1 to 7** (same `my-first-chatbot` folder: the café's MCP server, Chai the agent and
the chat page). Chai has many moving parts now: a router, a planner, a checker, tools on another server. Today we answer three
questions: **Does it still work after a change? Is the answer true? How fast is it, and how many tokens does it use?** With fast
JUnit tests that need **no AI model at all**, a few real tests with Ollama where **an AI judges the answers** (Spring AI evaluators),
and **Spring Boot Actuator + Micrometer** to watch tokens, time and tool calls. Everything still runs **on your own laptop**: no API
key, no paid service, no Docker.

```
 ./mvnw test                         ./mvnw test -Dgroups=ollama -DexcludedGroups=none        while it runs
 ─────────────────────────           ───────────────────────────────────────────────           ─────────────────────────────
 CafeToolsTest   7 rules (Java)      ChaiOllamaTest  the real model + PostgreSQL + MCP          /actuator/health
 ChaiAgentTest   7 agent paths       · the router picks the right route                         /actuator/metrics
                 (a FAKE model)      · RelevancyEvaluator: is the answer on topic?               gen_ai.client.token.usage
 SafePromptLogTest 3                 · FactCheckingEvaluator: is it in the handbook?             gen_ai.client.operation
 milliseconds, nothing else running  · a made-up claim must FAIL                                 spring.ai.tool, db.vector…
```

**Starting fresh?** Copy the episode 7 folder [`07-chatbot-agent`](../07-chatbot-agent) from this repo to your Desktop, rename it
`my-first-chatbot`, run `npm install` once inside `chat-ui`, set up PostgreSQL + pgvector as in episode 4, and you're exactly where
episode 8 starts.

**6 parts, 14 steps.** Tick each one as you go.

| Part | Step | |
|---|---|---|
| 1. Where we left off | 1. Recap episodes 1-7 · 2. Open it, run the tests, see the problem | ☐ ☐ |
| 2. What to test | 3. Four layers of checks for an AI app | ☐ |
| 3. Fast tests, no AI | 4. Make time testable · 5. Test the café's rules · 6. A fake model to test the agent · 7. Tag the slow tests | ☐ ☐ ☐ ☐ |
| 4. Real tests with Ollama | 8. A test against the real model · 9. Let an AI judge the answers | ☐ ☐ |
| 5. Watch it run | 10. Add Actuator · 11. Tokens, time and tool calls · 12. Log prompts safely | ☐ ☐ ☐ |
| 6. Honest numbers | 13. What the tests and metrics told us · 14. CPU only | ☐ ☐ |

Commands are shown for **macOS** first, then **Windows** (and Linux where it differs). More details, the Explorer tree and the reasons
behind our choices: [NOTES.md](NOTES.md). Every result below comes from real runs: [`output.txt`](output.txt).

**What you need** (official download links): **nothing new to install.** From episodes 1 to 7: Java 21 (Eclipse Temurin)
<https://adoptium.net/temurin/releases/?version=21> · Ollama <https://ollama.com/download> with `qwen3.5:4b` and `nomic-embed-text` ·
VS Code <https://code.visualstudio.com/download> + "Extension Pack for Java" · Node.js (LTS) <https://nodejs.org/en/download> ·
PostgreSQL 18 <https://www.postgresql.org/download/> + pgvector <https://github.com/pgvector/pgvector>. One new library,
`spring-boot-starter-actuator`, from the Spring Boot BOM (no version to type). JUnit 6, AssertJ and Mockito come with the test starter
that start.spring.io added in episode 1.

> **Tested for real** (Mac, Apple silicon), normally and with the chat model **forced onto the CPU only**: Java 21, Spring Boot 4.2.0,
> Spring AI 2.1.0-M1, JUnit 6.1.3, Mockito 5.24, Ollama 0.32.13, `qwen3.5:4b`, `nomic-embed-text`, PostgreSQL 18.7 + pgvector 0.8.2,
> the episode-7 MCP server. The Windows and Linux commands are the standard equivalents; we did not run them there.

---

## Part 1. Where we left off

### Step 1. Recap episodes 1-7
- **Episodes 1-3:** a Spring Boot + Spring AI chatbot on Ollama, a React chat page, a job description (`tutor.st`), a quiz, chat memory.
- **Episode 4:** RAG over the Cloudberry Café handbook (PostgreSQL + pgvector). **Episode 5:** four café tools.
- **Episode 6:** the tools moved into an MCP server (`cafe-mcp-server`, port 8081). **Episode 7:** Chai became an agent
  (`ChaiAgent`: route, plan, act, check), with safety limits and "Already sent" on the server.

```
my-first-chatbot/
├── cafe-mcp-server/            ← MCP server (8081): CafeTools.java (4 @McpTool methods)
│   └── src/test/java/…/CafeMcpServerApplicationTests.java     ← "the app starts" (from start.spring.io)
├── spring-ai-chat/             ← Chai (8080)
│   ├── src/main/java/com/hereandnowai/spring_ai_chat/
│   │   ├── ChaiAgent.java, ChatController.java, HandbookLoader.java, Quiz.java, QuizQuestion.java, Recipe.java, …
│   ├── src/main/resources/  docs/, prompts/ (tutor, handbook, router, planner, reviewer, quiz), application.properties
│   └── src/test/java/…/SpringAiChatApplicationTests.java       ← "the app starts" (from start.spring.io)
└── chat-ui/                    ← the chat page (5173)
```

### Step 2. Open it, run the tests, see the problem
VS Code → **File → Open Folder…** → `my-first-chatbot`. In a terminal, run the tests that came with the project:
```bash
cd spring-ai-chat
./mvnw test                     # Windows: .\mvnw.cmd test
```
With the MCP server not running, our result (episode 7 code):
```
[ERROR] Tests run: 1, Failures: 0, Errors: 1, Skipped: 0, Time elapsed: 7.436 s <<< FAILURE! -- in com.hereandnowai.spring_ai_chat.SpringAiChatApplicationTests
[ERROR]   SpringAiChatApplicationTests.contextLoads » IllegalState Failed to load ApplicationContext …
Caused by: java.net.ConnectException
[ERROR] BUILD FAILURE
```
With Ollama, PostgreSQL and the MCP server all running, it passes (45 s in episode 7), but it only proves that the app **starts**.
Three problems:
1. **We test nothing that matters:** the router, the plan limit, the leave rules, the check-and-fix loop.
2. **Every test needs everything running**, and is slow and a little random (it's a language model).
3. **We can't see inside:** how many tokens does a task use? How long does each model call take? Which tools ran?

And in episode 7 we saw that the agent's own checker misses things. Example (episode 8 run, before the tests):
"I'm Ava. Book tomorrow off for me. If that's refused, book the earliest day I'm allowed instead, and tell me who opens that day." →
the plan had only 1 step, the checker said OK, and the answer invented *"a team member named Leo will open that day"* (there is no Leo).

## Part 2. What to test

### Step 3. Four layers of checks for an AI app
1. **Plain Java rules** (the leave rules, the date parser, the safety limits): normal **unit tests**. Fast, exact, run them all the time.
2. **The agent's logic** (which route, how many steps, when to fix): unit tests with a **fake model** that always gives the same
   reply. Also fast and exact.
3. **The real model** (does Chai answer well?): a **few** slow tests with Ollama, where another model call **judges** the answer
   (Spring AI's evaluators). Run them before a release, not on every save.
4. **Running Chai** (tokens, time, tool calls, errors): **metrics** with Spring Boot Actuator and Micrometer, and a log that is safe to keep.

Official docs: Spring AI testing/evaluation <https://docs.spring.io/spring-ai/reference/api/testing.html> · Spring AI observability
<https://docs.spring.io/spring-ai/reference/observability/index.html> · Spring Boot Actuator
<https://docs.spring.io/spring-boot/reference/actuator/index.html>.

## Part 3. Fast tests, no AI

### Step 4. Make time testable
`CafeTools` asks `LocalDate.now()` for today. A test written today would fail tomorrow. So the clock becomes a field
(`cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/CafeTools.java`):
```java
    // Episode 8: the clock is a field, so a test can use a fixed date (Spring uses the real clock)
    private final Clock clock;

    public CafeTools() {
        this(Clock.systemDefaultZone());
    }

    CafeTools(Clock clock) {
        this.clock = clock;
    }
```
…and every `LocalDate.now()` / `LocalDateTime.now()` in the class becomes `LocalDate.now(clock)` / `LocalDateTime.now(clock)` (6 places;
VS Code: **Edit → Replace**). Spring still uses the public constructor with the real clock.

### Step 5. Test the café's rules
New file `cafe-mcp-server/src/test/java/com/hereandnowai/cafe_mcp_server/CafeToolsTest.java`
([full file](cafe-mcp-server/src/test/java/com/hereandnowai/cafe_mcp_server/CafeToolsTest.java)): 7 tests, a fixed Saturday.
```java
// Plain JUnit tests for the café's rules: no Spring, no AI model, no network. They run in milliseconds.
class CafeToolsTest {

    Clock saturday = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneId.of("UTC"));
    CafeTools tools = new CafeTools(saturday);

    @Test
    void tomorrowIsTooSoon() {
        assertThat(tools.requestLeave("Liam", "tomorrow"))
                .startsWith("Refused: Sunday 29 November 2026 is too soon")
                .contains("the earliest day you can ask for now is Saturday 12 December 2026");
    }

    @Test
    void onlyTeamMembersCanAskForLeave() {
        // the model once filled in its own name: Java must say no
        assertThat(tools.requestLeave("Chai", "22 December"))
                .isEqualTo("Refused: 'Chai' is not on the Cloudberry Café team. Ask the person for their first name.");
    }

    @Test
    void askingTwiceMakesOnlyOneRequest() {
        tools.requestLeave("Emma", "22 December");
        assertThat(tools.requestLeave("Emma", "Tuesday, December 22nd"))
                .startsWith("Already sent: leave request LR-1001");
    }
    // … bookingTwoWeeksAheadIsSent, theEarliestDayIsExactlyTwoWeeksAway, understandsTheWaysPeopleSayADay, rotaAndSpecials
}
```
Every test is a bug or a rule from an earlier episode: the model's own name (episode 5), "next Friday" and "Tuesday, December 22nd"
(episode 5), "Already sent" (episode 7). Run it:
```bash
cd cafe-mcp-server
./mvnw test
```
```
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.028 s -- in com.hereandnowai.cafe_mcp_server.CafeToolsTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, … -- in com.hereandnowai.cafe_mcp_server.CafeMcpServerApplicationTests
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
(The second test starts the server app; it needs nothing else.)

### Step 6. A fake model to test the agent
Spring AI's `ChatModel` is an interface, so a test can hand the `ChatClient` a **pretend model**. New file
`spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/FakeChatModel.java`
([full file](spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/FakeChatModel.java)):
```java
// A pretend AI model for unit tests: no Ollama, no waiting, the same answer every time.
// It looks at the system message to see WHO is asking (router, planner, worker, checker, tutor)
// and gives the scripted reply for that role. It also remembers every prompt, so a test can look at them.
class FakeChatModel implements ChatModel {

    final List<Prompt> prompts = new ArrayList<>();
    private final Map<String, Deque<String>> replies = new java.util.HashMap<>();

    FakeChatModel reply(String role, String... answers) { … }      // script the replies for one role

    @Override
    public ChatResponse call(Prompt prompt) { … }                     // find the role in the system message, answer

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.just(call(prompt));   // a "stream" with one piece
    }
}
```
New file `spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/ChaiAgentTest.java`
([full file](spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/ChaiAgentTest.java)). The real `ChaiAgent`, the real prompt
files, an in-memory chat memory, a Mockito mock for the vector store, and no tools:
```java
    ChaiAgent agent() {
        VectorStore noHandbook = mock(VectorStore.class);                 // finds nothing
        ToolCallbackProvider noTools = () -> new ToolCallback[0];         // no café tools
        return new ChaiAgent(ChatClient.builder(model), chatMemory, noHandbook, noTools,
                new ClassPathResource("prompts/handbook.st"), new ClassPathResource("prompts/tutor.st"),
                new ClassPathResource("prompts/router.st"), new ClassPathResource("prompts/planner.st"),
                new ClassPathResource("prompts/reviewer.st"));
    }

    @Test
    void aFailedCheckGetsOneFix() {
        model.reply(ROUTER, """
                {"route":"TASK","reason":"test"}""")
             .reply(PLANNER, """
                {"steps":["Book 18 December off"]}""")
             .reply(WORKER, "Refused: too soon.")
             .reply(TUTOR, "Your day off is booked!", "Sorry, that day was refused: it is too soon.")
             .reply(CHECKER, """
                {"answersEveryPart":true,"onlyUsesFacts":false,"problem":"It says booked, but it was refused."}""", """
                {"answersEveryPart":true,"onlyUsesFacts":true,"problem":""}""");

        String answer = ask(agent(), "Book 18 December off.");

        assertThat(answer).contains("Checked: fixing: It says booked, but it was refused.", "Checked: OK.");
        assertThat(answer).endsWith("Sorry, that day was refused: it is too soon.");
        assertThat(model.count(TUTOR)).isEqualTo(2);                      // the first draft and one fix
    }
```
The 7 tests: a Java question goes straight to the tutor (2 model calls, no plan) · a task is planned, done step by step and checked
(and the memory keeps only the question and the final answer) · a failed check gets one fix · never more than one fix · a plan is cut
after 3 steps · an empty router answer falls back to the handbook route · the history reaches the router (for "and tomorrow too?").

### Step 7. Tag the slow tests
The two "the app starts" tests need Ollama, PostgreSQL and the MCP server. Mark Chai's as slow with a JUnit **tag**
(`SpringAiChatApplicationTests.java`):
```java
// Starts the whole app: needs Ollama, PostgreSQL and the MCP server, so it is tagged "ollama" (episode 8)
@Tag("ollama")
@SpringBootTest
class SpringAiChatApplicationTests {
```
…and tell Maven to skip that tag unless you ask (`spring-ai-chat/pom.xml`, inside `<properties>`):
```xml
		<!-- episode 8: tests tagged "ollama" need Ollama, PostgreSQL and the MCP server, so ./mvnw test skips them.
		     Run them with: ./mvnw test -Dgroups=ollama -DexcludedGroups=none -->
		<excludedGroups>ollama</excludedGroups>
```
(`excludedGroups` and `groups` are settings of Maven's test runner, Surefire; the Spring Boot parent already configures it.) Now, with
**nothing else running** (no Ollama, no PostgreSQL, no MCP server):
```bash
cd spring-ai-chat
./mvnw test
```
```
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 6.490 s -- in com.hereandnowai.spring_ai_chat.ChaiAgentTest
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.052 s -- in com.hereandnowai.spring_ai_chat.SafePromptLogTest
[INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
The first agent test takes most of the time (Mockito and Spring AI warming up); the others take 14 to 230 milliseconds each.
`./mvnw package` now also works without the services. (`SafePromptLogTest` comes in step 12.)

## Part 4. Real tests with Ollama

### Step 8. A test against the real model
New file `spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/ChaiOllamaTest.java`
([full file](spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/ChaiOllamaTest.java)): the whole app, tagged `ollama`.
```java
@Tag("ollama")
@SpringBootTest
class ChaiOllamaTest {

    @Autowired ChaiAgent agent;
    @Autowired ChatClient.Builder judge;   // the evaluators use the same local model as a judge

    String ask(String question) {
        String chatId = UUID.randomUUID().toString();   // a new chat for each test (a chat id has at most 36 characters)
        List<String> pieces = agent.answer(question, "complete beginner", chatId).collectList().block();
        …
    }

    @Test
    void theRouterPicksTheRightRoute() {
        assertThat(agent.route("What is a Java record?", "(none)").route()).isEqualTo(ChaiAgent.Route.JAVA);
        assertThat(agent.route("What does our company's leave policy say?", "(none)").route()).isEqualTo(ChaiAgent.Route.HANDBOOK);
        assertThat(agent.route("Who closes on Friday?", "(none)").route()).isEqualTo(ChaiAgent.Route.CAFE_TOOLS);
    }

    @Test
    void theRulesStillComeFromJava() {
        String answer = ask("I'm Liam. Can I have tomorrow off?");
        // not "yes": the MCP server's Java code refuses (2-week rule); the model only explains it
        assertThat(answer.toLowerCase()).containsAnyOf("refused", "too soon", "two weeks", "2 weeks");
    }
```
**Our first run found a real bug:** we used `"test-" + UUID.randomUUID()` as the chat id (41 characters), and 3 tests failed with
`DataIntegrityViolation … INSERT INTO SPRING_AI_CHAT_MEMORY … value too long for type character varying(36)`: the memory table
(episode 3) allows 36 characters. A plain UUID is exactly 36. (The chat page already sends a plain UUID, so users never hit it.)

### Step 9. Let an AI judge the answers
Spring AI has two ready-made **evaluators** (`org.springframework.ai.chat.evaluation`). Each asks a model a yes/no question:
- `RelevancyEvaluator`: *is the answer in line with the question and the context?*
- `FactCheckingEvaluator`: *is the claim supported by the document?*
```java
    @Test
    void aHandbookAnswerIsBackedByTheHandbook() throws IOException {
        String answer = ask("How many days of paid annual leave do full-time team members get?");

        EvaluationResponse result = FactCheckingEvaluator.builder(judge).build()
                .evaluate(new EvaluationRequest(List.of(handbookPage("leave-policy.md")), answer));

        assertThat(answer).contains("25");
        assertThat(result.isPass()).as("every claim is in the leave policy").isTrue();
    }

    @Test
    void aMadeUpClaimIsCaught() throws IOException {
        // a control: if the judge says "yes" to this, the judge is useless
        String madeUp = "Full-time team members get 40 days of paid annual leave and a free parking space for their car.";
        EvaluationResponse result = FactCheckingEvaluator.builder(judge).build()
                .evaluate(new EvaluationRequest(List.of(handbookPage("leave-policy.md")), madeUp));
        assertThat(result.isPass()).as("the judge must reject a made-up claim").isFalse();
    }
```
(`aHandbookAnswerIsRelevant` does the same with `RelevancyEvaluator` for "Who is Pepper at Cloudberry Café?" and `cafe-faq.md`.) Start
the MCP server first (Ollama and PostgreSQL running), then:
```bash
cd spring-ai-chat
./mvnw test -Dgroups=ollama -DexcludedGroups=none
# PowerShell: .\mvnw.cmd test "-Dgroups=ollama" "-DexcludedGroups=none"
```
```
Q: Who is Pepper at Cloudberry Café?
A: Pepper is the café's cat, a ginger cat who sleeps in the window seat.
Q: How many days of paid annual leave do full-time team members get?
A: 25 days. That's what every full-time team member gets per year.
Q: I'm Liam. Can I have tomorrow off?
A: No, Liam, your request for tomorrow was refused because it's not yet two weeks away. You can't ask for leave until at least next week.
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 42.38 s -- in com.hereandnowai.spring_ai_chat.ChaiOllamaTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s -- in com.hereandnowai.spring_ai_chat.SpringAiChatApplicationTests
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
Green in **3 of 3** runs (38 to 55 s each). Things to know: the judge is the **same small model** (a bigger judge is better); an
evaluator passes **only if the reply is exactly "yes"** (Spring AI 2.1.0-M1 compares the trimmed text), so a chatty judge ("Yes, it is
supported.") fails it; and the made-up claim is the **control** that proves the judge can say no.

## Part 5. Watch it run

### Step 10. Add Actuator
`spring-ai-chat/pom.xml`, inside `<dependencies>`:
```xml
		<!-- episode 8: health and metrics at /actuator (Micrometer comes with it) -->
		<dependency>
			<groupId>org.springframework.boot</groupId>
			<artifactId>spring-boot-starter-actuator</artifactId>
		</dependency>
```
`spring-ai-chat/src/main/resources/application.properties`, at the end:
```properties
# Episode 8: observability. Health and metrics at http://localhost:8080/actuator/health and /actuator/metrics
management.endpoints.web.exposure.include=health,metrics
```
Restart Chai (MCP server first, as always) and open <http://localhost:8080/actuator/health>: `{"groups":["liveness","readiness"],"status":"UP"}`.

### Step 11. Tokens, time and tool calls
Spring AI reports every model call, tool call and vector search through **Micrometer**, Spring's metrics library. Ask Chai a few things in
the chat page, then open <http://localhost:8080/actuator/metrics>. The AI part of the list:
```
db.vector.client.operation, gen_ai.client.operation, gen_ai.client.token.usage, spring.ai.advisor, spring.ai.chat.client, spring.ai.tool
```
| Metric | What it counts | Useful tags |
|---|---|---|
| `gen_ai.client.token.usage` | tokens | `gen_ai.token.type` = `input` / `output` / `total`; `gen_ai.operation.name` = `chat` / `embedding` |
| `gen_ai.client.operation` | model calls and their time | `gen_ai.operation.name`, `gen_ai.request.model` |
| `spring.ai.tool` | tool calls and their time | `spring.ai.tool.definition.name` (e.g. `requestLeave`) |
| `db.vector.client.operation` | pgvector searches and inserts | `db.operation.name` = `query` / `add` |
| `spring.ai.chat.client`, `spring.ai.advisor` | `ChatClient` calls, each advisor | `spring.ai.advisor.name` |

Filter with `?tag=name:value`:
```bash
curl "localhost:8080/actuator/metrics/gen_ai.client.token.usage?tag=gen_ai.token.type:output"
curl "localhost:8080/actuator/metrics/spring.ai.tool?tag=spring.ai.tool.definition.name:requestLeave"
```
We read the counters before and after each question (normal mode):

| Route (question) | Model calls | Input tokens | Output tokens | Tool calls | Done |
|---|---|---|---|---|---|
| JAVA ("What is a Java record?") | 2 | 425 | 99-106 | 0 | 4.4-5.2 s |
| HANDBOOK ("What does our company's leave policy say?") | 2 | 1,419-1,512 | 103-108 | 0 | 8.5-8.8 s |
| CAFE_TOOLS ("Who closes on Friday?") | 3 | 1,799 | 81-82 | 1 | 5.7-6.0 s |
| TASK ("Book tomorrow off. If refused, book the earliest day…, and tell me who opens that day.") | 9-10 | 5,071-5,332 | 433-447 | 2-3 | 21.7-24.9 s |

A task costs about **12 times the input tokens** of a Java question. The handbook pages and the 4 tool descriptions are most of the
input. On a laptop that's time; with a paid model it would be money. (Two quirks we saw: the `total` token type counts the same tokens
again, so always filter by `input` or `output`; and streamed answers report the model as `qwen3.5:4bqwen3.5:4b`.)

### Step 12. Log prompts safely
Prompts contain what people type: names, e-mail addresses, phone numbers. Spring AI can log whole prompts
(`spring.ai.chat.observations.log-prompt=true`), but that's for your own laptop only. For a log you can keep, a small class logs only
the user's text and the answer, **shortened and with e-mail addresses and phone numbers masked**. New file
`spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/SafePromptLog.java`
([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/SafePromptLog.java)):
```java
public final class SafePromptLog {

    // Spring AI's SimpleLoggerAdvisor, with our own "what to print" (it logs at DEBUG level)
    public static SimpleLoggerAdvisor advisor() {
        return SimpleLoggerAdvisor.builder()
                .requestToString(SafePromptLog::describe)
                .responseToString(SafePromptLog::describe)
                .build();
    }

    // emma@example.com -> [email], +44 7700 900123 -> [phone]
    static String mask(String text) {
        if (text == null) return "";
        return text.replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "[email]")
                .replaceAll("\\+?\\d(?:[ ()-]?\\d){8,}", "[phone]");   // 9 or more digits
    }
    // … describe(request), describe(response), shorten(text): at most 120 characters, one line
}
```
In `ChaiAgent`'s constructor, one change: every model call of the agent now goes through it:
```java
        this.chatClient = builder.defaultAdvisors(SafePromptLog.advisor()).build();   // episode 8: log every call, safely
```
And in `application.properties`:
```properties
# Log every model call safely (SafePromptLog: short, e-mail addresses and phone numbers masked)
logging.level.org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor=DEBUG
# Full prompts in the log: OFF (the default). They can contain personal data. Turn on only on your own laptop, for debugging:
# spring.ai.chat.observations.log-prompt=true
```
"My email is emma@example.com and my phone is +44 7700 900123. What are today's specials?" → terminal 1:
```
request: user="My email is [email] and my phone is [phone]. What are today's specials?" messages=2
response: tool call(s) requested
request: user="My email is [email] and my phone is [phone]. What are today's specials?" messages=4
response: answer="Today's special is cloudberry pancakes with a maple flat white. Would you like to try them?"
```
The raw address appeared **0 times** in the log. `SafePromptLogTest` (3 tests) checks the masking, and that dates such as
`2026-12-22` and ids such as `LR-1001` stay readable. (The chat memory in PostgreSQL still stores what people type: that is a separate
decision, see NOTES.md.)

## Part 6. Honest numbers

### Step 13. What the tests and metrics told us
- **Fast tests:** 8 in the server + 10 in Chai, all green, with nothing else running. They pin down every rule and bug from episodes 5-7.
- **Real tests:** 6 of 6 green in 3 of 3 runs, 38-55 s per run. They found one real bug at once (the 36-character chat id).
- **The judge** said "no" to the made-up claim every time (3 of 3) and "yes" to the real answers (6 of 6). Three runs are not proof:
  real tests with a language model can still fail now and then; run them a few times before a release.
- **The checker inside the agent is not a test.** The Ava task above passed Chai's own check with an invented "Leo". Tests with fixed
  questions and an independent judge catch that kind of thing; metrics show where the time and tokens go.
- **Metrics:** a task used 9-10 model calls and about 5,000 input tokens; a Java question 2 calls and 425.

### Step 14. CPU only
The fast tests never touch the model, so they don't care about a graphics card. For everything else:
```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0            # the app, CPU only
./mvnw test -Dgroups=ollama -DexcludedGroups=none -Dspring.ai.ollama.chat.num-gpu=0              # the real tests, CPU only
# PowerShell: put each -D… argument in quotes
```
`ollama ps` showed `qwen3.5:4b … 100% CPU` in both. Our Mac was busy rendering videos at the same time (load average 50 to 60), so
these times are much higher than on a quiet laptop; the token and call counts are the same as in normal mode:

| Route | Model calls | Input tokens | Done (CPU only, busy machine) |
|---|---|---|---|
| JAVA | 2 | 425 | 127 s |
| CAFE_TOOLS | 3 | 1,799 | 116 s |
| HANDBOOK | 3 | 2,770 | 169 s |
| TASK (Mia: tomorrow refused, 12 December booked, Noah and Ava open) | 12 | 6,941 | 343 s |

All 4 answers were right (the server log shows the booking for Saturday 12 December).
The real tests, CPU only: **6 of 6 green** in 8 min 44 s (the made-up-claim check 9 s, the router 81 s, relevancy 140 s, fact check
175 s, rules 114 s), on the same busy machine.
The metrics make the point of episode 7 visible: on a CPU, every extra model call is tens of seconds.

**You built tests that need no AI, tests where an AI judges the AI, and a dashboard of numbers for your chatbot.**

---

## What changed today
- **New (server):** `CafeToolsTest.java` · **Changed (server):** `CafeTools.java` (a `Clock` field, two constructors, `now(clock)`)
- **New (Chai):** `SafePromptLog.java`; tests `FakeChatModel.java`, `ChaiAgentTest.java`, `ChaiOllamaTest.java`, `SafePromptLogTest.java`
- **Changed (Chai):** `pom.xml` (+ actuator, `excludedGroups`), `application.properties` (+ actuator exposure, log level),
  `ChaiAgent.java` (one line: `defaultAdvisors(SafePromptLog.advisor())`), `SpringAiChatApplicationTests.java` (`@Tag("ollama")`)
- **Unchanged:** the prompts, `ChatController.java`, `HandbookLoader.java`, `docs/`, the MCP server's `application.properties`, `chat-ui`

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `./mvnw test` fails with `ConnectException` | an untagged test starts the whole app | `@Tag("ollama")` on it (step 7) |
| `./mvnw test -Dgroups=ollama` runs **0** tests | `excludedGroups` in the pom still excludes `ollama` | add `-DexcludedGroups=none` |
| `value too long for type character varying(36)` | a chat id longer than 36 characters | use a plain UUID (step 8) |
| `No scripted reply for this system message` | the fake model has no reply for that role | add `.reply(ROLE, …)` in the test |
| `Cannot construct instance of …RouteDecision` in a unit test | the fake router reply is not valid JSON | check the JSON text block |
| An evaluator fails although the answer is right | the judge said more than "yes" | run again; or give the evaluator a stricter prompt (`.evaluationPrompt(…)`); or a bigger judge model |
| `/actuator/metrics` shows no `gen_ai.*` | no model call yet, or actuator missing | ask Chai something; check the pom |
| `/actuator/metrics` gives 404 | not exposed | `management.endpoints.web.exposure.include=health,metrics` |
| No `request: user=…` lines | log level not set | `logging.level.org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor=DEBUG` |
| Mockito prints a warning about a dynamically loaded agent | Java 21 notice | harmless in tests |

## Class exercises
1. Write a test for `whoIsOnShift("tomorrow")` with the fixed Saturday clock. Which shift is it?
2. Add a fake-model test: the router says `CAFE_TOOLS` → no plan, and the tutor answers. How many model calls?
3. Break a rule on purpose (change `plusWeeks(2)` to `plusWeeks(1)`) and run `./mvnw test`. Which test catches it?
4. Give `FactCheckingEvaluator` an answer that is half true: "25 days, and part-timers get 30 days." Does the judge catch it?
5. Ask Chai one task and one Java question, and compare `gen_ai.client.token.usage?tag=gen_ai.token.type:input` before and after each.
6. Add `[card]` masking for 16-digit card numbers to `SafePromptLog.mask` with a test first.

## Going further
- **Prometheus and Grafana:** `micrometer-registry-prometheus` + `prometheus` in `exposure.include` gives `/actuator/prometheus` for a
  dashboard (both free and open source; we stayed with the built-in endpoint).
- **Tracing:** Micrometer Tracing with OpenTelemetry shows one request's model calls, advisors and tool calls as a timeline.
- **Evaluate many questions:** a small CSV of questions and expected facts, run in a `@ParameterizedTest`, gives you a score per release.
- **Mask before you store:** an advisor that masks e-mail addresses before the memory advisor saves the message.

## Next episode
Chai is built, tested and observed with Spring AI. Java has a second popular AI library: **LangChain4j**. In the next episode we compare
the two side by side, on the same tasks, with tested numbers.

## Sources (official pages)
- Spring AI reference, testing and evaluation (`RelevancyEvaluator`, `FactCheckingEvaluator`): <https://docs.spring.io/spring-ai/reference/api/testing.html>
- Spring AI reference, observability (metric names, `log-prompt`): <https://docs.spring.io/spring-ai/reference/observability/index.html>
- Spring Boot reference, Actuator endpoints and metrics: <https://docs.spring.io/spring-boot/reference/actuator/index.html>
- Spring AI reference, advisors (`SimpleLoggerAdvisor`): <https://docs.spring.io/spring-ai/reference/api/advisors.html>
- JUnit user guide, tags: <https://docs.junit.org/current/user-guide/#writing-tests-tagging-and-filtering>
- Maven Surefire, `groups` / `excludedGroups`: <https://maven.apache.org/surefire/maven-surefire-plugin/test-mojo.html>

## Links
- Website: <https://hereandnowai.com> · YouTube: <https://youtube.com/@hereandnow_ai>
- Code (MIT): <https://github.com/hereandnowai/spring-ai-tutorial> (folder `08-chatbot-testing`)

Spring is a trademark of Broadcom Inc. and/or its subsidiaries. Java is a trademark of Oracle. PostgreSQL is a trademark of the
PostgreSQL Community Association. Other names are trademarks of their owners. HERE AND NOW AI is not affiliated with them.
