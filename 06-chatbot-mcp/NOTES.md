# Notes: Spring AI episode 6 of 10 (Chai uses an MCP server)

Extra details for the episode: versions, choices we made after testing, the honest numbers, Windows and Linux commands and the
project tree. Real outputs and timings: [`output.txt`](output.txt). The class handout is [`README.md`](README.md).

## Versions used
| Tool | Version |
|---|---|
| Java | 21 (our test: OpenJDK 21.0.10, Homebrew build; any Java 21 works) |
| Spring Boot | 4.2.0 (both apps) |
| Spring AI | 2.1.0-M1 (both apps). start.spring.io wrote `2.1.0` for the new server on 28 Nov 2026; we set it to `2.1.0-M1` to match Chai |
| New in the server | `spring-boot-starter-webmvc`, `spring-ai-starter-mcp-server-webmvc` 2.1.0-M1 (start.spring.io: "Spring Web" + "Model Context Protocol Server") |
| New in Chai | `spring-ai-starter-mcp-client` 2.1.0-M1 (Streamable HTTP and SSE over the JDK `HttpClient`) |
| MCP Java SDK | `io.modelcontextprotocol.sdk:mcp-core` 2.0.0 (picked by the Spring AI BOM) |
| MCP protocol | Streamable HTTP, endpoint `POST /mcp`; the server answered `protocolVersion 2025-06-18` to curl and `2025-11-25` to Chai (each side offers its newest) |
| Ollama / chat model | 0.32.13 / `qwen3.5:4b` (`think=false`, `num-ctx=8192`, `temperature=0.7`, unchanged) |
| PostgreSQL / pgvector | 18.7 (port 5433) / 0.8.2, database `chai` (episode 4, unchanged) |
| Ports | **8080 Chai**, **8081 cafe-mcp-server**, 5173 Vite, 5433 PostgreSQL, 11434 Ollama |

## What each step changes (the files here are the finished state after step 14)
- Steps 1–3: nothing (recap, open the folder, the idea).
- Step 4: new folder `cafe-mcp-server/` from start.spring.io (Maven, Java 21, Boot 4.2.0, group `com.hereandnowai`, artifact
  `cafe-mcp-server`, package `com.hereandnowai.cafe_mcp_server`, dependencies Spring Web + Model Context Protocol Server), unzipped
  inside `my-first-chatbot`; `pom.xml`: `<spring-ai.version>2.1.0-M1</spring-ai.version>`.
- Step 5: `CafeTools.java` moved from `spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/` to
  `cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/`; package line; imports `org.springframework.ai.mcp.annotation.McpTool`
  / `McpToolParam` instead of `org.springframework.ai.tool.annotation.Tool` / `ToolParam`; `annotations = @McpTool.McpAnnotations(…)`
  hints; the comment at the top. The Java logic is unchanged from episode 5.
- Step 6: `cafe-mcp-server/src/main/resources/application.properties`: `server.port=8081`, `spring.ai.mcp.server.name/version/instructions/protocol`.
- Step 7: new folder `cafe-mcp-server/requests/` with 5 JSON messages (`initialize`, `initialized`, `tools-list`, `call-who-is-on-shift`,
  `call-request-leave`); run the server; curl.
- Step 8: `spring-ai-chat/pom.xml`: + `spring-ai-starter-mcp-client`.
- Step 9: `spring-ai-chat/src/main/resources/application.properties`: + `spring.ai.mcp.client.streamable-http.connections.cafe.url=http://localhost:8081`,
  + `spring.ai.mcp.client.name=chai`.
- Step 10: `ChatController.java`: import `org.springframework.ai.tool.ToolCallbackProvider`; the field and the constructor parameter
  change type `CafeTools` → `ToolCallbackProvider`; `.tools(cafeTools)` → `.toolCallbacks(cafeTools)`.
- Steps 11–12: no code (start order, tests).
- Step 13: `prompts/tutor.st`: + 1 line ("If a tool fails, say that you couldn't check it right now. Never guess what a tool would have said.").
- Step 14: CPU-only run.
- Restart rules: a change in the server → restart the server, then (best) Chai, so it lists the tools again. A change in Chai → restart Chai.

## Choices we made after testing (deviations from the plan)
1. **A separate app, not a Maven module.** `cafe-mcp-server` is its own Spring Boot project next to `spring-ai-chat` (its own `mvnw`,
   its own `pom.xml`), exactly what start.spring.io gives. No parent POM: beginners run each app with the same command as before.
2. **Streamable HTTP, not SSE or stdio.** It is the current MCP transport for servers that run on their own (one address, `POST /mcp`),
   and the default in Spring AI 2.1 (`spring.ai.mcp.server.protocol` defaults to `STREAMABLE`; we write it out). SSE is the older HTTP
   transport; stdio would make Chai start the server as a child process, which hides it (we want two terminals to watch).
3. **`@McpTool` instead of `@Tool`.** Both work on the server side (a `ToolCallbackProvider` bean of `@Tool` methods is also exposed),
   but `@McpTool` is the MCP-native annotation, needs no extra `@Bean`, and carries MCP's tool hints (`readOnlyHint`, `destructiveHint`).
   The tool names stay the method names, so `tutor.st` ("always call requestLeave") still fits.
4. **The tools moved; they are not copied.** Chai has no local tools any more: one source of truth. Exercise 1 shows the payoff: a new
   tool on the server needs no change in Chai's code.
5. **`ToolCallbackProvider` injected by type.** With `spring-ai-starter-mcp-client`, Spring AI 2.1.0-M1 creates one bean
   `mcpToolCallbacks` (a `SyncMcpToolCallbackProvider`) with a callback per listed tool, for all connections. It is *not* added to
   every `ChatClient` automatically, so `/stream` passes it with `.toolCallbacks(cafeTools)` (only `/stream` gets tools, as in episode 5).
6. **Port 8081 for the server, 8080 for Chai** (Chai's address in `App.jsx` stays the same, so the chat page doesn't change).
7. **No accent in `.properties`.** `instructions=… Café …` arrived as `CafÃ©` (Spring Boot reads `.properties` as ISO-8859-1); we wrote
   `Cafe`. The tool descriptions come from Java (UTF-8) and keep "Café".
8. **One more `tutor.st` line (step 13)**, added after we saw Chai invent the specials twice when a tool call failed after a server
   restart. With it: 6 of 6 failed calls were reported honestly.
9. **curl with JSON files** (`-d @requests/…json`) instead of JSON typed on the command line: the same command works in bash, zsh,
   PowerShell (`curl.exe`) and Command Prompt, with no quoting trouble.
10. **The MCP Inspector is only mentioned** (Going further): we didn't run it (it is an npm tool; this series sticks to tools we already
    installed). curl shows the same three messages.

## Honest numbers (details in output.txt)
- Through MCP, normal mode: single questions 8 of 8 (date, specials, rota, two tools in one question); memory + booking 4 of 4; hook
  2 of 2; "Can I have tomorrow off?" refused 4 of 4; no name → `name=Chai` / `name=me` refused, Chai asked for the name 2 of 2;
  Java/handbook questions 3 of 3 without a tool. Same as episode 5 (in-process tools).
- Earlier run of the same set through MCP (before the step-13 line): 12 of 12 single questions, memory + booking 4 of 4, Liam refused 4 of 4,
  no name 2 of 2, tutor/handbook 2 of 2.
- Still weak (as in episode 5): the long-chat follow-up "And can I have tomorrow off too?" didn't call the tool (0 of 2). Invented
  details in 2 booking answers ("confirmed there are no conflicts with other people's leave", "not more than two people will be off"):
  the tool checks neither.
- The MCP hop: 10 `tools/call` requests with curl took 2–20 ms (most about 3 ms); two tool calls of one answer reached the server 3–12 ms
  apart (in-process in episode 5: 1–2 ms). The time a user feels is the model (two turns per tool question), not MCP.
- Speed, normal: first words 1.6–6.6 s for tool questions, 2–3 s without a tool.
- Speed, chat model on the CPU only: tool questions first words 21–32 s (done 22–38 s), two outliers 61–64 s while another project used
  the same Ollama (26.5 and 31.8 s when asked again); the Java question 10 s; the first question after a start 23 s (model load).
  6 of 6 CPU tool answers right.
- Failure cases (normal mode, `tutor.st` without the step-13 line): server not running → Chai doesn't start; server stopped → 6 of 6 honest
  "connection error" answers; server restarted → the next 1–2 tool calls fail (stale session), then Chai reconnects by itself; the model
  invented the specials in 2 of 4 restarts. With the step-13 line: 6 of 6 honest, 0 invented.
- Another project used the same Ollama at times during our runs; a few times may be a little high.

## Things to know
- **Start order:** the MCP server first, then Chai. With the default `spring.ai.mcp.client.initialized=true`, the client says hello at
  start-up and Chai fails to start without the server (`Client failed to initialize by explicit API call` → `java.net.ConnectException`).
  With `--spring.ai.mcp.client.initialized=false` Chai *does* start without the server (we tried), but then **every** `/stream` request
  fails with HTTP 500 until the server is up (even questions without a tool: Chai lists the tools first), and the chat page shows "Sorry,
  I can't reach the chatbot app". Once the server was running, the next question worked (`Emma and Lucas close on Friday.`). We keep
  the default: a clear error at start-up is easier to understand.
- **Where the logs are:** `TOOL CALLED` lines are printed by the server (terminal 3). Chai prints the hello (`LifecycleInitializer : Server
  response with Protocol …`) and, if a call fails, `SyncMcpToolCallback : Exception while tool calling`.
- **Sessions:** Streamable HTTP keeps a session per client (`Mcp-Session-Id` header). After a server restart the old id is unknown
  (`Server does not recognize session … Invalidating.`); the client starts a new session on a later call.
- **Two warnings at Chai's start-up are harmless:** `SyncMcpSamplingProvider : No sampling methods found`, `SyncMcpElicitationProvider :
  No elicitation methods found` (optional MCP client features we don't use).
- **Tool names:** the client keeps the server's names (`whoIsOnShift`). If two servers offer the same name, Spring AI renames the second
  with `alt_1_`, `alt_2_`… (we saw `alt_1_currentDateTime` … `alt_4_whoIsOnShift` with two copies of the server; exercise 4).
- **Request timeout:** 20 s by default on both sides (`spring.ai.mcp.client.request-timeout`, `spring.ai.mcp.server.request-timeout`).
- **The server has no security.** Fine on your laptop (it only listens on your machine's ports); never put it on a network without
  authentication.
- `requests/initialize.json` asks for protocol `2025-06-18`; the server agrees on a version it supports.
- Mac: one harmless red `ERROR … MacOSDnsServerAddressStreamProvider` line at Chai's start-up (episode 1).

## Windows equivalents
Not run on Windows (no Windows machine); these are the standard equivalents.

| macOS / Linux | Windows (PowerShell) |
|---|---|
| `cd cafe-mcp-server` then `./mvnw spring-boot:run` | `cd cafe-mcp-server` then `.\mvnw.cmd spring-boot:run` |
| `cd spring-ai-chat` then `./mvnw spring-boot:run` | `cd spring-ai-chat` then `.\mvnw.cmd spring-boot:run` |
| CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"` |
| `curl -i -s localhost:8081/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -d @requests/initialize.json` | the same with `curl.exe` (PowerShell's `curl` is a different command); Windows 10/11 include `curl.exe` |
| `-H "Mcp-Session-Id: <id>"` | same |
| `cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/CafeTools.java` | `cafe-mcp-server\src\main\java\com\hereandnowai\cafe_mcp_server\CafeTools.java` |
| Port check: `lsof -i :8081` | `netstat -ano \| findstr :8081` |
| Stop an app: `Ctrl+C` | `Ctrl+C` (answer `Y` to "Terminate batch job?") |
| Starting fresh: copy `05-chatbot-tools` to `~/Desktop/my-first-chatbot` | copy it to `C:\Users\<you>\Desktop\my-first-chatbot` |

Linux: same commands as macOS.

## Explorer tree after this episode (VS Code Explorer, folder `my-first-chatbot`)
Build output (`target/`, `node_modules/`) not shown. VS Code shows `com/hereandnowai/…` on one line (compact folders).
```
my-first-chatbot
├── cafe-mcp-server                                   (new: step 4) ← the MCP server, port 8081
│   ├── .mvn/wrapper/maven-wrapper.properties
│   ├── requests                                      (new: step 7)
│   │   ├── call-request-leave.json
│   │   ├── call-who-is-on-shift.json
│   │   ├── initialize.json
│   │   ├── initialized.json
│   │   └── tools-list.json
│   ├── src
│   │   ├── main
│   │   │   ├── java/com/hereandnowai/cafe_mcp_server
│   │   │   │   ├── CafeMcpServerApplication.java     (from start.spring.io)
│   │   │   │   └── CafeTools.java                    (moved here: step 5)
│   │   │   └── resources
│   │   │       └── application.properties            (step 6)
│   │   └── test/java/com/hereandnowai/cafe_mcp_server/CafeMcpServerApplicationTests.java
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   └── pom.xml                                       (step 4: spring-ai.version 2.1.0-M1)
├── spring-ai-chat                                    ← Chai, the MCP client, port 8080
│   ├── src
│   │   ├── main
│   │   │   ├── java/com/hereandnowai/spring_ai_chat
│   │   │   │   ├── ChatController.java               (changed: step 10)
│   │   │   │   ├── HandbookLoader.java               (unchanged)
│   │   │   │   ├── Quiz.java, QuizQuestion.java, Recipe.java (unchanged)
│   │   │   │   └── SpringAiChatApplication.java
│   │   │   │   (CafeTools.java is gone: moved to the server)
│   │   │   └── resources
│   │   │       ├── docs                              (unchanged)
│   │   │       ├── prompts/handbook.st, prompts/quiz.st (unchanged), prompts/tutor.st (changed: step 13)
│   │   │       ├── static, templates
│   │   │       └── application.properties            (changed: step 9)
│   │   └── test/java/com/hereandnowai/spring_ai_chat/SpringAiChatApplicationTests.java
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   └── pom.xml                                       (changed: step 8)
└── chat-ui                                           (unchanged)
```
Tests: `cafe-mcp-server`: `./mvnw test` needs nothing else (1 test, passed in about 3 s). `spring-ai-chat`: `./mvnw test` starts the whole app, so it
needs PostgreSQL, Ollama **and** the MCP server running (1 test, passed in about 5 s).

## How the tests were run (for re-runs)
- Java 21 (`JAVA_HOME`), PostgreSQL 18 on port 5433, Ollama running.
- Server: `./mvnw spring-boot:run` in `cafe-mcp-server` (wait for `Started CafeMcpServerApplication`); Chai: `./mvnw spring-boot:run`
  in `spring-ai-chat` (wait for `Stored 9 chunks`).
- Questions: `curl -sN "http://localhost:8080/stream?q=…&chatId=…"` with `-w '%{time_starttransfer} %{time_total}'`; tool calls from the
  server's log.
- MCP by hand: the `requests/*.json` files with curl as in README step 7.
- Failure tests: stop the server (Ctrl+C) with Chai running; start it again; start Chai with no server.
- All apps stopped at the end (ports 8080 and 8081 free) and `ollama stop qwen3.5:4b`.
