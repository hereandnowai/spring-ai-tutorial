# Spring AI Tutorial, Episode 6 of 10: Your Java AI Chatbot Uses an MCP Server (MCP Server + Client)

**HERE AND NOW AI** · *AI is Good* · class handout

Episode 6 of 10 of **Spring AI for Java Developers** on the [HERE AND NOW AI YouTube channel](https://youtube.com/@hereandnow_ai).
This episode **continues the chatbot from episodes 1 to 5** (same `my-first-chatbot` folder). In episode 5 Chai got four café
tools, but they live **inside** Chai: no other AI app can use them. Today we move them into their own small app, an **MCP server**
(`cafe-mcp-server`, port 8081), and Chai becomes an **MCP client** that finds and calls those tools over HTTP. **MCP** (the Model
Context Protocol) is an open standard, so any MCP client can use the same server. Memory, the handbook and the chat page keep
working, and everything still runs **on your own laptop**: no API key, no bill, no graphics card needed.

```
 chat page (5173) ──► Chai, the MCP CLIENT (8080) ──── MCP over HTTP: POST /mcp ────► cafe-mcp-server, the MCP SERVER (8081)
                        qwen3.5:4b + memory + handbook     "tools/list"  ──────────────►   currentDateTime, todaysSpecials,
                                                           "tools/call whoIsOnShift" ──►   whoIsOnShift, requestLeave
                                                           ◄── "Friday: … closing shift: Emma and Lucas"   (episode 5's Java code)
```

**Starting fresh?** Copy the episode 5 folder [`05-chatbot-tools`](../05-chatbot-tools) from this repo to your Desktop, rename it
`my-first-chatbot`, run `npm install` once inside `chat-ui`, set up PostgreSQL + pgvector as in episode 4, and you're exactly where
episode 6 starts.

**6 parts, 14 steps.** Tick each one as you go.

| Part | Step | |
|---|---|---|
| 1. Where we left off | 1. Recap episodes 1-5 · 2. Open it, check it runs, see the problem | ☐ ☐ |
| 2. What MCP is | 3. One plug for every AI app | ☐ |
| 3. Build the café's MCP server | 4. Create `cafe-mcp-server` · 5. Move the tools in · 6. Configure it · 7. Run it and talk to it with curl | ☐ ☐ ☐ ☐ |
| 4. Chai becomes an MCP client | 8. Add the MCP client library · 9. Tell Chai where the server is · 10. Use the server's tools in `/stream` | ☐ ☐ ☐ |
| 5. End to end | 11. Start all three, in order · 12. Ask Chai, watch the server | ☐ ☐ |
| 6. When the server is down | 13. What breaks, and one more line in `tutor.st` · 14. CPU only, honest numbers | ☐ ☐ |

Commands are shown for **macOS** first, then **Windows** (and Linux where it differs). More Windows commands, the Explorer
tree and the reasons behind our choices: [NOTES.md](NOTES.md). Every result below comes from real runs: [`output.txt`](output.txt).

**What you need** (official download links): **nothing new to install.** From episodes 1 to 5: Java 21 (Eclipse Temurin)
<https://adoptium.net/temurin/releases/?version=21> · Ollama <https://ollama.com/download> with `qwen3.5:4b` and `nomic-embed-text` ·
VS Code <https://code.visualstudio.com/download> + "Extension Pack for Java" · Node.js (LTS) <https://nodejs.org/en/download> ·
PostgreSQL 18 <https://www.postgresql.org/download/> + pgvector <https://github.com/pgvector/pgvector>. New today: a second Spring Boot
project from <https://start.spring.io> and one new library in Chai (`spring-ai-starter-mcp-client`), both from the Spring AI BOM.

> **Tested for real** (Mac, Apple silicon), normally and with the chat model **forced onto the CPU only**: Java 21, Spring Boot
> 4.2.0, Spring AI 2.1.0-M1 (both apps), MCP Java SDK 2.0.0 (picked by the BOM), Ollama 0.32.13, `qwen3.5:4b`, `nomic-embed-text`,
> PostgreSQL 18.7 + pgvector 0.8.2 on port 5433. The Windows and Linux commands are the standard equivalents; we did not run them there.

---

## Part 1. Where we left off

### Step 1. Recap episodes 1-5
- **Episodes 1-2:** a Spring Boot + Spring AI chatbot on Ollama, a React chat page, Chai's job description (`tutor.st`), a quiz.
- **Episode 3:** a chat memory per conversation. **Episode 4:** RAG over the Cloudberry Café handbook (PostgreSQL + pgvector).
- **Episode 5:** tool calling: `CafeTools.java` with four `@Tool` methods (`currentDateTime`, `todaysSpecials`, `whoIsOnShift`,
  `requestLeave`), handed to the model with `.tools(cafeTools)`; Java checks every rule.

```
my-first-chatbot/
├── spring-ai-chat/                                  ← Chai (Spring Boot + Spring AI), port 8080
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/hereandnowai/spring_ai_chat/
│       │   ├── CafeTools.java                       ← the 4 tools (episode 5)
│       │   ├── ChatController.java                  ← /stream: memory + handbook + .tools(cafeTools)
│       │   ├── HandbookLoader.java, Quiz.java, QuizQuestion.java, Recipe.java, SpringAiChatApplication.java
│       └── resources/
│           ├── docs/ (4 handbook files), prompts/tutor.st, prompts/handbook.st, prompts/quiz.st
│           └── application.properties
└── chat-ui/                                         ← the chat page (React + Vite), port 5173
```

### Step 2. Open it, check it runs, see the problem
VS Code → **File → Open Folder…** → `my-first-chatbot` on your Desktop. Ollama and PostgreSQL running, then:
```bash
# terminal 1                         # Windows: .\mvnw.cmd spring-boot:run
cd spring-ai-chat
./mvnw spring-boot:run               # wait for: Stored 9 chunks from 4 files in pgvector
# terminal 2
cd chat-ui
npm run dev
```
Open <http://localhost:5173>: "Who closes on Friday?" → *"Emma and Lucas close on Friday."* and terminal 1 shows
`TOOL CALLED: whoIsOnShift(day=Friday)`. It works. **The problem:** the tools are locked inside Chai. Another AI app (a second
chatbot, an AI assistant in your editor, a desktop AI app) can't use them, and every change to a tool means restarting Chai, the
handbook loader and all. The episode-5 cliffhanger: *what if another app wants the same café tools?*

## Part 2. What MCP is

### Step 3. One plug for every AI app
**MCP, the Model Context Protocol**, is an open standard (<https://modelcontextprotocol.io>) for connecting AI apps to tools and
data. Think of a USB-C port for AI: build the tools once as an **MCP server**, and every app that speaks MCP (an **MCP client**) can
plug in.
- **Server:** offers tools (also resources and prompts). Today: `cafe-mcp-server` with the four café tools.
- **Client:** lives inside an AI app (the **host**) and talks to one server. Today: Chai.
- Three messages do the job (JSON-RPC): `initialize` (hello), `tools/list` (which tools do you have?), `tools/call` (run this one).
- **Transport:** how the messages travel. **stdio** (the client starts the server as a program on the same computer) or
  **Streamable HTTP** (the server runs on its own and listens on one address, `POST /mcp`). We use Streamable HTTP: two separate apps.

The model still never runs code: it asks Chai, Chai asks the MCP server, the server runs the Java method.
Official docs: Spring AI MCP <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-overview.html> · MCP specification
<https://modelcontextprotocol.io/specification>.

## Part 3. Build the café's MCP server

### Step 4. Create `cafe-mcp-server`
Go to <https://start.spring.io> and choose:

| Field | Value |
|---|---|
| Project / Language | Maven / Java |
| Spring Boot | 4.2.0 |
| Group / Artifact | `com.hereandnowai` / `cafe-mcp-server` |
| Packaging / Java | Jar / 21 |
| Dependencies | **Spring Web** and **Model Context Protocol Server** |

**Generate**, unzip, and put the `cafe-mcp-server` folder **inside `my-first-chatbot`**, next to `spring-ai-chat` and `chat-ui`.
VS Code shows it in the Explorer straight away (same open folder).

Open `cafe-mcp-server/pom.xml`. start.spring.io wrote the newest Spring AI version; set it to the one Chai uses, so both apps
match:
```xml
<spring-ai.version>2.1.0-M1</spring-ai.version>
```
(When we made this episode, start.spring.io wrote `2.1.0`. If you keep the newer version in both apps, that's fine too.) The
dependencies it added: `spring-boot-starter-webmvc` and `spring-ai-starter-mcp-server-webmvc` (the MCP server, served by Spring MVC).

### Step 5. Move the tools in
**Move** `CafeTools.java` from Chai to the server: drag it in the Explorer from `spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/`
to `cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/` (if VS Code offers to update the package, say yes; otherwise
change the first line yourself). Then three small edits ([full file](cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/CafeTools.java)):
1. `package com.hereandnowai.cafe_mcp_server;`
2. The imports and annotations: `@Tool` → **`@McpTool`**, `@ToolParam` → **`@McpToolParam`**
   (`org.springframework.ai.mcp.annotation.McpTool`, `org.springframework.ai.mcp.annotation.McpToolParam`).
3. Optional but good manners: tell clients which tools only **read**:
```java
    @McpTool(description = "Get today's specials at Cloudberry Café. The specials change every day.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true))   // only reads: safe to call any time
    public String todaysSpecials() { … unchanged … }

    @McpTool(description = "Book a day off: send a leave request for one day to Olivia, the café manager. "
            + "This tool checks the leave rules itself, so always call it; never decide the rules yourself.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false))   // changes something, deletes nothing
    public String requestLeave(
            @McpToolParam(description = "First name of the team member, for example Emma") String name,
            @McpToolParam(description = "The day off, as the person said it: tomorrow, next Friday, 22 December or 2026-12-22") String day) {
        … unchanged: the 4 checks from episode 5 …
    }
```
Everything else (the maps, the team check, the 2-week rule, `toDate`, the `TOOL CALLED` log lines) is the same Java as in episode 5.
The class keeps `@Component`: the MCP server starter finds every `@McpTool` method in your beans and registers it.

### Step 6. Configure it
`cafe-mcp-server/src/main/resources/application.properties`:
```properties
spring.application.name=cafe-mcp-server
# Chai runs on 8080, so the café's MCP server gets 8081
server.port=8081

# Who we are, when an MCP client asks
spring.ai.mcp.server.name=cafe-mcp-server
spring.ai.mcp.server.version=1.0.0
# (no accents in .properties files: Spring Boot reads them as ISO-8859-1)
spring.ai.mcp.server.instructions=Live information and actions for the team of Cloudberry Cafe, a made-up coffee shop
# Streamable HTTP: one address, POST /mcp. It is the default in Spring AI 2.1; written out to be clear.
spring.ai.mcp.server.protocol=STREAMABLE
```
(We first wrote "Café" in `instructions` and a client received "CafÃ©": `.properties` files are read as ISO-8859-1, so we avoid the accent.)

### Step 7. Run it and talk to it with curl
A new terminal (terminal 3):
```bash
cd cafe-mcp-server
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run
```
Our log:
```
Registered tools: 4
Tomcat started on port 8081 (http) with context path '/'
Started CafeMcpServerApplication in 0.811 seconds (process running for 0.956)
```
Now speak MCP by hand. The folder [`cafe-mcp-server/requests`](cafe-mcp-server/requests) has the JSON messages. Terminal 4, inside
`cafe-mcp-server` (Windows: type `curl.exe` instead of `curl`):
```bash
# 1. hello: the answer's header carries this conversation's session id
curl -i -s localhost:8081/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -d @requests/initialize.json
```
```
HTTP/1.1 200
Mcp-Session-Id: e9675b3c-9d86-4890-8a86-97c30e327b2f
Content-Type: application/json

{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18", … "serverInfo":{"name":"cafe-mcp-server","version":"1.0.0"},
 "instructions":"Live information and actions for the team of Cloudberry Cafe, a made-up coffee shop"}}
```
Copy **your** `Mcp-Session-Id` and send it with every next message (replace `<id>`):
```bash
curl localhost:8081/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -H "Mcp-Session-Id: <id>" -d @requests/initialized.json
curl localhost:8081/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -H "Mcp-Session-Id: <id>" -d @requests/tools-list.json
curl localhost:8081/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" -H "Mcp-Session-Id: <id>" -d @requests/call-who-is-on-shift.json
```
Our answers (shortened; full ones in `output.txt`): `initialized` → HTTP `202`; `tools/list` → the four tools with their descriptions,
JSON schemas and hints (`"readOnlyHint":true` for the three lookups); `tools/call whoIsOnShift {"day":"Friday"}` →
```
data: {"jsonrpc":"2.0","id":3,"result":{"content":[{"type":"text","text":"Friday: opening shift: Liam and James; closing shift: Emma and Lucas"}],"isError":false}}
```
and terminal 3 prints `TOOL CALLED: whoIsOnShift(day=Friday)`. No AI model was involved: an MCP server is just a program that
lists and runs tools. `call-request-leave.json` sends a real request (`Sent: leave request LR-1001 for Emma…`).

## Part 4. Chai becomes an MCP client

### Step 8. Add the MCP client library
`spring-ai-chat/pom.xml`, inside `<dependencies>` (no version: the Spring AI BOM picks it):
```xml
<!-- add: Chai becomes an MCP client (episode 6) -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-mcp-client</artifactId>
</dependency>
```
And `CafeTools.java` is gone from Chai (you moved it in step 5).

### Step 9. Tell Chai where the server is
`spring-ai-chat/src/main/resources/application.properties`, add at the end:
```properties
# The café's MCP server (episode 6). "cafe" is a name we pick; Spring AI adds /mcp to the address.
spring.ai.mcp.client.streamable-http.connections.cafe.url=http://localhost:8081
# Chai's name when it says hello to an MCP server
spring.ai.mcp.client.name=chai
```
At start-up the MCP client starter connects to every server listed here, says `initialize`, and asks `tools/list`. More servers?
Add more lines with other names (`connections.weather.url=…`).

### Step 10. Use the server's tools in `/stream`
`ChatController.java`: three small changes, the rest stays ([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChatController.java)):
```java
import org.springframework.ai.tool.ToolCallbackProvider;

    private final ToolCallbackProvider cafeTools;    // Chai's toolbox: the café's tools, from the MCP server

    // ...and the café's tools from the MCP server (the MCP client starter connects and lists them for us)
    public ChatController(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
            ToolCallbackProvider cafeTools, @Value("classpath:/prompts/handbook.st") Resource handbookPrompt) {
```
```java
                .toolCallbacks(cafeTools)                                        // the tools Chai may use (via MCP)
```
`CafeTools` → `ToolCallbackProvider`, and `.tools(...)` → `.toolCallbacks(...)`. A `ToolCallbackProvider` is a box of ready-made tool
callbacks: here, one for each tool the server listed. When the model asks for `whoIsOnShift`, its callback sends `tools/call` to the
server. The tool names stay the same (`whoIsOnShift`, …), and so do `tutor.st` and `handbook.st`.

## Part 5. End to end

### Step 11. Start all three, in order
1. **Terminal 3:** the MCP server (`cd cafe-mcp-server`, `./mvnw spring-boot:run`): wait for `Started CafeMcpServerApplication`.
2. **Terminal 1:** Chai (**Ctrl+C**, then `./mvnw spring-boot:run`; the first run downloads the new library). Look for the hello:
```
LifecycleInitializer : Server response with Protocol: 2025-11-25, … tools=ToolCapabilities[listChanged=true]],
                       Info: Implementation[name=cafe-mcp-server, … version=1.0.0 …] and Instructions Live information and actions for the team of Cloudberry Cafe…
Started SpringAiChatApplication in 1.44 seconds (process running for 1.597)
Stored 9 chunks from 4 files in pgvector
```
3. **Terminal 2:** the chat page keeps running (`npm run dev`).

**Order matters:** start the server first. Chai without its server doesn't start at all (step 13).

### Step 12. Ask Chai, watch the server
Same questions as in episode 5, in the chat page. The `TOOL CALLED` lines now appear in **terminal 3 (the server)**, not in Chai's:
```
03:42:16.013  CafeTools  TOOL CALLED: whoIsOnShift(day=Friday)
03:42:23.137  CafeTools  TOOL CALLED: todaysSpecials()
03:42:23.146  CafeTools  TOOL CALLED: whoIsOnShift(day=today)
03:44:08.686  CafeTools  TOOL CALLED: requestLeave(name=Emma, day=Friday 18 December)
```
- "Who closes on Friday?" → *"Emma and Lucas close on Friday."* · "What's today's special, and who is on the closing shift today?" →
  *"Today's special is cloudberry pancakes and a maple flat white. The closing shift today is with Sophia and Emma."* (two tools in one go)
- "My name is Emma. I work at Cloudberry Café." → "Please book 22 December off for me." → *"Your leave request for 22 December has
  been sent. Olivia will approve or decline it soon."* (memory + a tool on another server: 4 of 4)
- "I'm Liam. Can I have tomorrow off?" → *"No, Liam, your request for tomorrow was refused because it's only one week away. You need to
  ask at least two weeks in advance. The next available day off I can book for you right now is Saturday, December 12th."* (4 of 4 refused
  by the server's Java; "only one week away" is the model's slip: it is one day)
- "Please book me a day off next Friday." → the server log shows `name=Chai`, then `name=me`; both refused; *"I need your first name to
  book a day off."* (2 of 2)
- Java and handbook questions: answered as before, no tool call (3 of 3).

All single questions right in 8 of 8 new chats, bookings 4 of 4 + 2 of 2 (hook), the rules 4 of 4: the same as episode 5, now through
MCP. The extra hop costs only **milliseconds**: 10 `tools/call` requests with curl took 2 to 20 ms (most about 3 ms). One weak spot stays from episode 5: in a long chat the follow-up "And can I have tomorrow off too?" didn't use the tool (0 of 2).

## Part 6. When the server is down

### Step 13. What breaks, and one more line in `tutor.st`
Two apps means two things that can fail. We tried all three cases:
- **Server not running when Chai starts:** Chai **doesn't start**: `Client failed to initialize by explicit API call` … `Caused by:
  java.net.ConnectException`. Start the server first. (Need Chai to start anyway? See NOTES.md, "Things to know".)
- **Server stopped while Chai runs:** the tool call fails (`Exception while tool calling` in Chai's log). Chai said so honestly in
  6 of 6 (*"I don't know the special for today. I tried to check, but there was a connection error."*). Non-tool questions still work.
- **Server restarted while Chai runs:** the server forgot Chai's session (`Server does not recognize session … Invalidating.`), so the
  next one or two tool calls fail, then Chai reconnects by itself. Here the small model **invented** an answer in 2 of 4 restarts:
  *"Today's specials are the Cloudberry Croissant and Berry Smoothie."* (the real ones: cloudberry pancakes and a maple flat white).

The fix is one more line at the end of `spring-ai-chat/src/main/resources/prompts/tutor.st`:
```
If a tool fails, say that you couldn't check it right now. Never guess what a tool would have said.
```
With it: after 4 server restarts, 6 failed tool calls, **6 of 6** honest (*"I couldn't check today's specials right now."*), and the next
calls worked again by themselves. Lesson: remote tools fail sometimes; tell the model what to do then, and check the server log.

### Step 14. CPU only, honest numbers
```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0
# PowerShell: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"
```
(Only Chai needs it: the MCP server has no AI model.) Our numbers:

| | normal | CPU only |
|---|---|---|
| question without a tool | first words 2-3 s | 10 s (done 20 s) |
| question with a tool (via MCP) | first words 1.6-6.6 s | 21-32 s (done 22-38 s); twice 61-64 s |

The MCP hop is milliseconds; the time is the model (two turns for a tool question). The two 61-64 s answers came while another
project was using the same Ollama; asked again, the same questions took 26.5 and 31.8 s. Every CPU answer was right (6 of 6 tool
answers, with the `TOOL CALLED` lines on the server). Your wording and timings will differ.

**You built an MCP server, and your chatbot uses it.**

---

## What changed today
- **New project:** `cafe-mcp-server/` (from start.spring.io: `pom.xml` with Spring AI 2.1.0-M1, `CafeMcpServerApplication.java`,
  `application.properties`, the `requests/` JSON files)
- **Moved:** `CafeTools.java` from `spring-ai-chat` to `cafe-mcp-server` (package line, `@Tool` → `@McpTool`, `@ToolParam` → `@McpToolParam`, hints)
- **Changed in Chai:** `pom.xml` (+ `spring-ai-starter-mcp-client`), `application.properties` (+2 lines), `ChatController.java`
  (`ToolCallbackProvider`, `.toolCallbacks(cafeTools)`), `prompts/tutor.st` (+1 line)
- **Unchanged:** `handbook.st`, `HandbookLoader.java`, `docs/`, `chat-ui` (the chat page), `quiz.st`, `Recipe.java`, `Quiz.java`, `QuizQuestion.java`

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| Chai: `Client failed to initialize by explicit API call` · `java.net.ConnectException` | the MCP server isn't running (or another port) | start `cafe-mcp-server` first; check `connections.cafe.url` |
| Chai: `required a bean of type 'org.springframework.ai.tool.ToolCallbackProvider'` | `spring-ai-starter-mcp-client` missing | step 8, then restart |
| Chai: `required a bean of type '…CafeTools'` | the old `CafeTools` parameter is still in `ChatController` | step 10 |
| Server: `Registered tools: 0` | annotations still `@Tool`, or `@Component` missing | step 5 |
| Server: `Port 8081 was already in use` | another copy running | stop it, or change `server.port` and Chai's `connections.cafe.url` |
| curl: `HTTP 400` / `406` | `Accept: application/json, text/event-stream` or `Content-Type` header missing | copy the whole command |
| curl: HTTP 400 `Session ID missing` | `Mcp-Session-Id` header missing | send the id from the `initialize` answer |
| curl after a server restart: session errors | the old `Mcp-Session-Id` is unknown now | run `initialize` again and use the new id |
| Answers say "CafÃ©" | an accent in `application.properties` | write `Cafe`, or `Café` |
| Tool answers right after a server restart fail or sound invented | the server forgot the session; Chai reconnects on the next call | step 13 line in `tutor.st`; ask again; restart Chai after restarting the server |
| `TOOL CALLED` lines missing in Chai's terminal | they moved to the server's terminal | look at terminal 3 |

## Class exercises
1. Add a fifth tool to the **server only**: `isCafeOpenNow()` (`@McpTool`). Restart the server, then Chai. Ask "Is the café open right now?".
   Chai's code doesn't change.
2. Use curl to call `requestLeave` with `"name":"Chai"`. What does the server answer?
3. Stop the server and ask Chai "Who closes on Friday?". Then remove the last line of `tutor.st`, restart Chai, and try again.
4. Start a second copy of the server on port 8083 (`-Dspring-boot.run.arguments=--server.port=8083`) and connect Chai to both
   (`connections.cafe2.url=http://localhost:8083`). What does Chai's log say about the tool names after the first question? (We saw
   `Tool name 'currentDateTime' already exists. Using unique tool name 'alt_1_currentDateTime'`, up to `alt_4_whoIsOnShift`.)
5. Look at the `annotations` in `tools/list`. Which tools say `readOnlyHint: true`?

## Going further
- **Other MCP clients:** the same server works with any MCP client that supports Streamable HTTP, for example an AI assistant in your
  editor or a desktop AI app: point it at `http://localhost:8081/mcp`. The official **MCP Inspector**
  (<https://modelcontextprotocol.io/docs/tools/inspector>) lists and calls tools in a browser. (We tested with curl and Chai only.)
- **stdio servers:** for a server on the same computer, clients can start it as a program instead (`spring.ai.mcp.client.stdio…`,
  server `spring.ai.mcp.server.stdio=true`).
- **Security:** our server has no login. Before you put an MCP server on a network, add authentication (Spring Security, OAuth2; see
  the Spring AI MCP security docs) and never expose actions to strangers.
- **More than tools:** MCP servers can also offer resources (`@McpResource`) and prompts (`@McpPrompt`).
- **Use other people's servers:** many MCP servers exist (files, Git, databases…). Chai connects to them the same way.

## Next episode
Chai can now answer from the handbook, use tools, and reach a server. But it still does one thing per question, and in long chats it
sometimes forgets to use its tools. In the next episode Chai becomes an **agent**: it decides which route a question needs, makes a
plan for bigger tasks, and checks its own answer.

## Sources (official pages)
- Spring AI reference, MCP overview: <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-overview.html>
- Spring AI reference, MCP server Boot starter (properties, Streamable HTTP): <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html>
- Spring AI reference, MCP client Boot starter (`streamable-http.connections`): <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-client-boot-starter-docs.html>
- Spring AI reference, MCP annotations (`@McpTool`, `@McpToolParam`): <https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-overview.html>
- Model Context Protocol: <https://modelcontextprotocol.io> · specification (transports, Streamable HTTP, sessions): <https://modelcontextprotocol.io/specification>

## Links
- Website: <https://hereandnowai.com> · YouTube: <https://youtube.com/@hereandnow_ai>
- Code (MIT): <https://github.com/hereandnowai/spring-ai-tutorial> (folder `06-chatbot-mcp`)

Spring is a trademark of Broadcom Inc. and/or its subsidiaries. Java is a trademark of Oracle. PostgreSQL is a trademark of the
PostgreSQL Community Association. Other names are trademarks of their owners. HERE AND NOW AI is not affiliated with them.
