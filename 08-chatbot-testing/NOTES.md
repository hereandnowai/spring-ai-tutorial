# Notes: Spring AI episode 8 of 10 (test and watch Chai)

Extra details for the episode: versions, choices we made after testing, the honest numbers, Windows and Linux commands and the
project tree. Real outputs and timings: [`output.txt`](output.txt). The class handout is [`README.md`](README.md).

## Versions used
| Tool | Version |
|---|---|
| Java | 21 (our test: OpenJDK 21.0.10, Homebrew build; any Java 21 works) |
| Spring Boot / Spring AI | 4.2.0 / 2.1.0-M1 (both apps, unchanged) |
| New library | `spring-boot-starter-actuator` 4.2.0 (Spring Boot BOM; brings Micrometer) in Chai only |
| Test libraries (already there since episode 1, via `spring-boot-starter-webmvc-test` → `spring-boot-starter-test`) | JUnit 6.1.3 (Jupiter), AssertJ 3.27.7, Mockito 5.24.0 |
| Evaluators | `RelevancyEvaluator`, `FactCheckingEvaluator` (`org.springframework.ai.chat.evaluation`, in `spring-ai-client-chat` 2.1.0-M1: no extra dependency) |
| Ollama / chat model | 0.32.13 / `qwen3.5:4b` (`think=false`, `num-ctx=8192`, `temperature=0.7`), also the judge |
| PostgreSQL / pgvector | 18.7 (port 5433) / 0.8.2, database `chai` |
| Ports | 8080 Chai, 8081 cafe-mcp-server, 5173 Vite, 5433 PostgreSQL, 11434 Ollama |
| Not used | Docker / Testcontainers (not needed: the slow tests use the local services), paid services, API keys |

## What each step changes (the files here are the finished state after step 14)
- Steps 1–3: nothing (recap, run the old test, the idea).
- Step 4: `cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/CafeTools.java`: `import java.time.Clock;`, field `private final Clock clock;`,
  `public CafeTools() { this(Clock.systemDefaultZone()); }`, `CafeTools(Clock clock)`, and `LocalDate.now()` → `LocalDate.now(clock)`,
  `LocalDateTime.now()` → `LocalDateTime.now(clock)` (6 places).
- Step 5: new `cafe-mcp-server/src/test/java/com/hereandnowai/cafe_mcp_server/CafeToolsTest.java` (7 tests).
- Step 6: new `spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/FakeChatModel.java` and `ChaiAgentTest.java` (7 tests).
- Step 7: `spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/SpringAiChatApplicationTests.java`: `@Tag("ollama")`;
  `spring-ai-chat/pom.xml`: `<excludedGroups>ollama</excludedGroups>` in `<properties>`.
- Steps 8–9: new `spring-ai-chat/src/test/java/com/hereandnowai/spring_ai_chat/ChaiOllamaTest.java` (5 tests, tagged `ollama`).
- Step 10: `spring-ai-chat/pom.xml`: + `spring-boot-starter-actuator`; `application.properties`: + `management.endpoints.web.exposure.include=health,metrics`.
- Step 11: no code (read `/actuator/metrics`).
- Step 12: new `spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/SafePromptLog.java` and `src/test/…/SafePromptLogTest.java`
  (3 tests); `ChaiAgent.java`: `builder.defaultAdvisors(SafePromptLog.advisor()).build()`; `application.properties`:
  `logging.level.org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor=DEBUG` and the commented `log-prompt` line.
- Steps 13–14: no code.

## Choices we made after testing (deviations from the plan)
1. **A fake `ChatModel`, not a mocked `ChatClient`.** `ChatClient`'s fluent API (`prompt().system().user().advisors()…`) is painful to mock.
   A tiny class that implements `ChatModel` lets the real `ChatClient`, the real advisors, the real structured-output parsing and the real
   prompt files run, so the test checks what Chai really does. It picks the reply by a piece of the system message ("You sort the
   messages" = router, …) and records every prompt.
2. **Mockito only for the `VectorStore`** (it returns an empty list by default: "the handbook finds nothing"). The tools are an empty
   `ToolCallbackProvider` lambda; the memory is a real in-memory `MessageWindowChatMemory`.
3. **A `Clock` in `CafeTools`, two constructors.** Spring uses the public no-argument one (the real clock); tests use the package-private
   one with `Clock.fixed(...)`. No Spring config needed.
4. **JUnit tags + Surefire `excludedGroups` as a Maven property**, so `./mvnw test` and `./mvnw package` need no services, and
   `-Dgroups=ollama -DexcludedGroups=none` runs the slow ones. (`-DexcludedGroups=` with an empty value is awkward in PowerShell, so we use a
   tag name that doesn't exist: `none`.) The server's `CafeMcpServerApplicationTests` is not tagged: it starts in about 2 s with nothing else.
5. **The judge is the same local model** (`ChatClient.Builder` from the app). Free and offline; a bigger judge would be better
   (Going further). A **control test** (a made-up claim must fail) proves the judge can say no.
6. **The evaluators' default prompts.** We planned stricter prompts in case the judge answered "Yes." instead of "yes" (Spring AI 2.1.0-M1
   passes only on the exact trimmed word); in our 3 runs the defaults worked, so we kept them and documented the risk.
7. **Plain UUIDs as chat ids in tests** after the first run failed on the 36-character `conversation_id` column.
8. **The built-in `/actuator/metrics` endpoint**, no Prometheus/Grafana: nothing to install, and it shows every Spring AI meter. Only
   `health` and `metrics` are exposed (never expose everything: `env` and `heapdump` leak secrets).
9. **`SafePromptLog` on top of `SimpleLoggerAdvisor`** (Spring AI's own logging advisor, with custom "what to print" functions) instead of
   `spring.ai.chat.observations.log-prompt=true`, which logs whole prompts. The phone pattern needs 9+ digits so that dates like
   `2026-12-22` (8 digits) and `LR-1001` stay readable (our first pattern, 7+ digits, would have masked ISO dates; we changed it before the first run).
10. **Tests only for things we saw break or that are rules.** Every `CafeToolsTest` case comes from an episode-5/7 finding; the agent
    tests cover each branch of `ChaiAgent` (routes, plan limit, fix loop, fallback, history).

## Honest numbers (details in output.txt)
- Fast tests, nothing else running: server 8 tests green (`CafeToolsTest` 7 in 1.0 s; 2.5 s while the Mac was busy), Chai 10 tests green
  (`ChaiAgentTest` 7 in 6.5 s, of which the first test is most of it: 14–230 ms for the others; `SafePromptLogTest` 3 in 0.05 s).
  `./mvnw test` including Maven's own start and compile: 35–54 s on our (busy) machine.
- Real tests (`-Dgroups=ollama -DexcludedGroups=none`, Ollama + PostgreSQL + MCP server): first run 3 errors (the 36-character chat id), then
  6 of 6 green in 3 of 3 runs, 38–55 s per run; per test: made-up claim 1.8 s, router 6.6 s, relevancy 10.1 s, fact check 7.5 s, rules 7.7 s.
- The judge: "yes" for the real answers 6 of 6, "no" for the made-up claim 3 of 3. Small samples: a language-model test can still fail
  now and then.
- Metrics per question (normal mode): JAVA 2 model calls, 425 input / ~100 output tokens, 4.4–5.2 s; HANDBOOK 2 calls, ~1,450 / ~105,
  8.5–8.8 s; CAFE_TOOLS 3 calls, 1,799 / ~81, 1 tool call, 5.7–6.0 s; TASK 9–10 calls, ~5,200 / ~440, 2–3 tool calls, 21.7–24.9 s.
- Safe log: the raw e-mail address appeared 0 times in the log of a run where we typed it.
- The agent's own checker passed an invented answer ("a team member named Leo will open that day") in our first run of the day: the
  reason to test with fixed questions and an independent judge.
- CPU only: (load average 50–60) JAVA 127 s, CAFE_TOOLS 116 s, HANDBOOK 169 s, TASK 343 s (12 model calls, 6,941 input tokens), all 4 right. Real tests CPU only (`-Dspring.ai.ollama.chat.num-gpu=0` on the Maven command line reaches the test JVM; `ollama ps`: 100% CPU): 6 of 6 green in 8 min 44 s (per test 9–175 s).
- The Mac was rendering videos during most of these runs (load average 20 to 100), so all times are higher than on a quiet laptop.

## Things to know
- **Metric names** (Spring AI 2.1.0-M1): `gen_ai.client.operation` (timer, model calls), `gen_ai.client.token.usage` (counter, tag
  `gen_ai.token.type` = input/output/total), `spring.ai.chat.client`, `spring.ai.advisor`, `spring.ai.tool` (tag
  `spring.ai.tool.definition.name`), `db.vector.client.operation`. They follow the OpenTelemetry "GenAI" naming.
- **`total` double counts** if you add all token types: filter by `input` or `output`.
- **`gen_ai.response.model` = `qwen3.5:4bqwen3.5:4b`** for streamed answers (the model name of each piece is joined): a quirk of this
  milestone; filter by `gen_ai.request.model` instead.
- The embedding calls (handbook loading, each handbook search) are counted too: `gen_ai.operation.name:embedding`.
- `MAX` in a timer is the maximum of the last couple of minutes (Micrometer's rolling window), so it can show 0.0 later.
- **The memory still stores raw text** in PostgreSQL (`spring_ai_chat_memory`). `SafePromptLog` only protects the log. For real users, mask
  before storing (an advisor in front of the memory advisor), or keep the memory short-lived.
- `SimpleLoggerAdvisor` logs at DEBUG; with the level set only for that class, the rest of the log stays at INFO.
- Mockito may print "A Java agent has been loaded dynamically" on Java 21: harmless in tests.
- The `@SpringBootTest` tests run `HandbookLoader` too, which empties and refills `vector_store` (episode 4's demo flag). Don't run the
  slow tests while the app is answering real users from the same database.

## Windows equivalents
Not run on Windows (no Windows machine); these are the standard equivalents.

| macOS / Linux | Windows (PowerShell) |
|---|---|
| `./mvnw test` | `.\mvnw.cmd test` |
| `./mvnw test -Dgroups=ollama -DexcludedGroups=none` | `.\mvnw.cmd test "-Dgroups=ollama" "-DexcludedGroups=none"` |
| `./mvnw test -Dtest=CafeToolsTest` (one class) | `.\mvnw.cmd test "-Dtest=CafeToolsTest"` |
| `curl "localhost:8080/actuator/metrics/gen_ai.client.token.usage?tag=gen_ai.token.type:output"` | `curl.exe "localhost:8080/actuator/metrics/gen_ai.client.token.usage?tag=gen_ai.token.type:output"` (or open it in the browser) |
| CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"` |
| `cafe-mcp-server/src/test/java/com/hereandnowai/cafe_mcp_server/CafeToolsTest.java` | `cafe-mcp-server\src\test\java\com\hereandnowai\cafe_mcp_server\CafeToolsTest.java` |
| Test reports: `target/surefire-reports/` | `target\surefire-reports\` |

Linux: same commands as macOS. VS Code: the **Testing** view (flask icon, with the Extension Pack for Java) runs single tests with a click;
it does not apply Maven's `excludedGroups`, so a click on `ChaiOllamaTest` runs it (and needs the services).

## Explorer tree after this episode (VS Code Explorer, folder `my-first-chatbot`)
Build output (`target/`, `node_modules/`) not shown.
```
my-first-chatbot
├── cafe-mcp-server                                   ← MCP server, port 8081
│   ├── requests/ (5 JSON files, episode 6)
│   ├── src
│   │   ├── main/java/com/hereandnowai/cafe_mcp_server
│   │   │   ├── CafeMcpServerApplication.java
│   │   │   └── CafeTools.java                        (changed: step 4, a Clock)
│   │   ├── main/resources/application.properties
│   │   └── test/java/com/hereandnowai/cafe_mcp_server
│   │       ├── CafeMcpServerApplicationTests.java
│   │       └── CafeToolsTest.java                    (new: step 5)
│   └── pom.xml, mvnw, mvnw.cmd, HELP.md, .gitignore, .gitattributes, .mvn/
├── spring-ai-chat                                    ← Chai, port 8080
│   ├── src
│   │   ├── main
│   │   │   ├── java/com/hereandnowai/spring_ai_chat
│   │   │   │   ├── ChaiAgent.java                    (changed: step 12, one line)
│   │   │   │   ├── ChatController.java               (unchanged)
│   │   │   │   ├── HandbookLoader.java               (unchanged)
│   │   │   │   ├── Quiz.java, QuizQuestion.java, Recipe.java (unchanged)
│   │   │   │   ├── SafePromptLog.java                (new: step 12)
│   │   │   │   └── SpringAiChatApplication.java
│   │   │   └── resources
│   │   │       ├── docs/, prompts/                   (unchanged)
│   │   │       ├── static, templates
│   │   │       └── application.properties            (changed: steps 10 and 12)
│   │   └── test/java/com/hereandnowai/spring_ai_chat
│   │       ├── ChaiAgentTest.java                    (new: step 6)
│   │       ├── ChaiOllamaTest.java                   (new: steps 8-9, tagged "ollama")
│   │       ├── FakeChatModel.java                    (new: step 6)
│   │       ├── SafePromptLogTest.java                (new: step 12)
│   │       └── SpringAiChatApplicationTests.java     (changed: step 7, tagged "ollama")
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   └── pom.xml                                       (changed: steps 7 and 10)
└── chat-ui                                           (unchanged)
```

## How the tests were run (for re-runs)
- Java 21 (`JAVA_HOME`). Fast tests: `./mvnw test` in each app with Ollama, PostgreSQL and the MCP server **stopped** (ports 8080/8081 free).
- Slow tests: PostgreSQL + Ollama running, `cafe-mcp-server` started, Chai **not** running (the test starts its own copy), then
  `./mvnw test -Dgroups=ollama -DexcludedGroups=none`, three times.
- Metrics: Chai started (`./mvnw spring-boot:run`), questions with `curl -sN "http://localhost:8080/stream?q=…&chatId=…"`, counters read with
  curl from `/actuator/metrics/...` before and after each question.
- Per-test times: `target/surefire-reports/*.xml`.
- All apps stopped at the end (ports 8080 and 8081 free) and `ollama stop qwen3.5:4b`.
