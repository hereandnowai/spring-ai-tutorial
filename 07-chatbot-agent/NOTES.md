# Notes: Spring AI episode 7 of 10 (Chai becomes an agent)

Extra details for the episode: versions, choices we made after testing, the honest numbers, Windows and Linux commands and the
project tree. Real outputs and timings: [`output.txt`](output.txt). The class handout is [`README.md`](README.md).

## Versions used
| Tool | Version |
|---|---|
| Java | 21 (our test: OpenJDK 21.0.10, Homebrew build; any Java 21 works) |
| Spring Boot / Spring AI | 4.2.0 / 2.1.0-M1 (both apps, unchanged from episode 6) |
| New libraries | **none**: the agent is Java around `ChatClient` (structured output, tool callbacks, chat memory, `Flux.create` from Reactor, which Spring AI already brings) |
| Ollama / chat model | 0.32.13 / `qwen3.5:4b` (`think=false`, `num-ctx=8192`, `temperature=0.7`, unchanged) |
| MCP server | `cafe-mcp-server` from episode 6 (+ one check in `requestLeave`, step 12) |
| PostgreSQL / pgvector | 18.7 (port 5433) / 0.8.2, database `chai` |
| Ports | 8080 Chai, 8081 cafe-mcp-server, 5173 Vite, 5433 PostgreSQL, 11434 Ollama |

## What each step changes (the files here are the finished state after step 14)
- Steps 1–3: nothing (recap, start all three, the idea).
- Step 4: new `spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChaiAgent.java` (`@Service`): constants `MAX_STEPS`, `MAX_FIXES`,
  the enum `Route` and the records `RouteDecision`, `Plan`, `Review`; the constructor (builder, `ChatMemory`, `VectorStore`,
  `ToolCallbackProvider`, 5 prompt files); the memory and handbook advisors move here from `ChatController`.
- Step 5: new `prompts/router.st`; `ChaiAgent.answer(...)`, `route(...)`, `reply(...)`, `history(...)`.
- Step 6: `ChatController.java`: constructor `(ChatClient.Builder builder, ChaiAgent agent)`; `/stream` returns `agent.answer(q, level, chatId)`;
  the fields `memory`, `handbook`, `cafeTools`, `tutorPrompt` and their imports are removed (they live in `ChaiAgent` now).
- Step 7: new `prompts/planner.st`; `ChaiAgent.plan(...)`.
- Step 8: `ChaiAgent.act(...)` (the worker's instructions are a text block in the method).
- Step 9: `ChaiAgent.task(...)` (`Flux.create`, `sink.next`, `chatMemory.add`) and `write(...)`.
- Step 10: new `prompts/reviewer.st`; `ChaiAgent.review(...)`.
- Step 11: the check-and-fix loop in `task(...)`.
- Step 12: `spring-ai-chat/src/main/resources/application.properties`: + `spring.ai.tools.limits.max-total-tool-calls=6`,
  + `spring.ai.tools.limits.on-limit-exceeded=return-error-response`; `cafe-mcp-server/.../CafeTools.java`: `requestLeave` answers
  "Already sent …" for the same name and day (check 4).
- Steps 13–14: no code.

## Choices we made after testing (deviations from the plan)
1. **Routing first, for every message.** It costs one extra model call (about 1.5–2.5 s on our machine, normal mode; the router answers
   with a tiny JSON object) but fixes the two big weaknesses of episodes 5–6: the handbook pages no longer get in the way of tool
   questions (route `CAFE_TOOLS` has no handbook), and Java questions skip the handbook search and the tool descriptions.
2. **`HANDBOOK` keeps the tools** (episode 6's way): if the router sends a live question there by mistake, it can still be answered.
   If the router's JSON is empty, Chai falls back to that route too.
3. **The planner splits the request into its parts, in the person's own words** (`planner.st`). Two earlier planners failed: a planner
   that was given the list of tools copied that list into almost every plan ("Check today's date", "Get today's specials" for a
   question about Monday's rota) and twice left out a requested part, and the answer then invented it ("Monday is when Sarah opens the
   café"); with an example in the prompt ("Send a leave request for Emma…") it used the name Emma for a person who never gave a name.
   Splitting a sentence is an easier job for a 4B model, and the worker picks the tool.
4. **The worker sees the whole request, the earlier messages and the results so far**, so it finds the name ("I'm Emma") and "that day".
5. **The checker answers two yes/no questions; Java decides** (`Review.pass()`). A free "pass/fail + feedback" checker passed 12 of 12
   answers, including two with invented facts. A "list the problems" checker wrote a page of doubts (one check took 115 s) and found
   problems that weren't there. Two booleans + a 20-word problem worked best of the three.
6. **Fix once (`MAX_FIXES = 1`), then say "please double-check"** instead of looping. Each round is two more model calls.
7. **"No Java code" in the writer's instructions**: Chai is still a Java tutor (`tutor.st` says "If code helps, show one small Java
   method"), and one café answer came with a made-up method `canWorkShift(...)`.
8. **Progress lines in the chat page** (`Plan: …`, `Step 1 done.`, `Checked: OK.`) through `Flux.create` and `sink.next`: no change in
   `App.jsx`, and you see the agent work. The memory only stores the question and the final answer.
9. **History as plain text** (the last 6 messages) for the router, the planner and the worker. We add it with string concatenation, not
   with template parameters: a Java answer in the history contains `{ }`, which a template would try to fill in.
10. **`requestLeave` became safe to repeat (server side).** In our first full run the agent sent the same leave request twice in 2 of 14
    tasks (once the plan had the booking twice, once "My name is Emma" became a step that also booked). The MCP server now answers
    "Already sent: leave request LR-… No new request was made." for the same name and day. Rule: an agent may repeat a step, so every
    action should be safe to repeat (idempotent).
11. **A cap on tool calls** (`spring.ai.tools.limits.*`, new in Spring AI 2.1): at most 6 tool calls per answer, and the model gets an
    error message instead of an exception. The defaults are 40 per tool and 150 in total, with `throw`.

## Honest numbers (details in output.txt)
- Single questions: 16 of 16 right, the router picked the expected route 16 of 16 (JAVA, HANDBOOK, CAFE_TOOLS).
- Two independent parts ("book … and tell me who …"): episode 6 was already right 9 of 9 in 3–7 s (both tools at once). The agent: 26 of 28
  right in 7–26 s. **For these, the planner is overkill**: slower, not better.
- One part depends on another (the fair test: fresh server, a different person per request, 9 requests): episode 6 right 3 of 9 and
  said "I have booked…" without any `requestLeave` call 4 times. The agent: right 7 of 9; 1 false "booked" (the router sent it to
  `CAFE_TOOLS`), 1 booking although the condition ("if I am on the closing shift") was false. **This is where the agent helps.**
- Long-chat follow-up "And can I have tomorrow off too?": 7 of 7 (episode 6: 0 of 2; episode 5: 1 of 4).
- Duplicate actions: 2 of 14 tasks sent the same leave request twice before the server's "Already sent" check.
- The checker asked for a fix in 15 of 50 tasks. Helpful examples: it caught "only Lucas" when the facts said "Emma and Lucas", and an
  invented "her phone". Harmful: twice its "problem" was wrong and the fix made the answer worse (once dropping Emma from the rota). With
  "Already sent" facts it got confused ("facts say it has been refused").
- Speed, normal mode: simple routes first words 1.9–8.6 s (episode 6: 1.6–6.6 s; the router adds 1.5–2.5 s); tasks done in 13–31 s.
  The Mac was also rendering videos during part of these runs (load average up to about 100), so some times are high.
- CPU only: one answer, 408 s to first words (router 4 min 19 s) on the heavily loaded machine: not typical, so we stopped. From the call
  counts and episode 6's quiet-machine CPU numbers (21–32 s per tool answer): simple routes roughly 30–45 s, tasks several minutes.

## Things to know
- **Model calls per message:** JAVA / HANDBOOK / CAFE_TOOLS: router + 1 answer (+1 per tool turn). TASK: router + planner + one worker call
  per step (each with its tool turns) + writer + checker (+ writer + checker if it fixes) = 5–9 calls.
- **Structured output with Ollama:** `AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT` sends the JSON schema of `RouteDecision`, `Plan` and
  `Review` to Ollama, so the reply always parses; the *content* can still be wrong (a plan with a duplicated step).
- **The router log line** `AGENT route=… because: …` shows the model's reason; it is the first place to look when an answer is odd.
- **Text glued before an answer** ("…Let me ask about your leave.Today's special…") still happens on the `CAFE_TOOLS` route when the model
  writes before a tool call (episode 5).
- **`Flux.create(...).subscribeOn(Schedulers.boundedElastic())`**: the task's model calls block, so they run on Reactor's thread pool for
  blocking work, not on the web server's thread.
- Restart order as in episode 6: the MCP server first, then Chai. After changing `CafeTools.java`, restart the server and then Chai.

## Windows equivalents
Not run on Windows (no Windows machine); these are the standard equivalents.

| macOS / Linux | Windows (PowerShell) |
|---|---|
| `cd cafe-mcp-server` then `./mvnw spring-boot:run` | `cd cafe-mcp-server` then `.\mvnw.cmd spring-boot:run` |
| `cd spring-ai-chat` then `./mvnw spring-boot:run` | `cd spring-ai-chat` then `.\mvnw.cmd spring-boot:run` |
| CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"` |
| `cd chat-ui` then `npm run dev` | same (`npm.cmd run dev` if scripts are blocked) |
| `src/main/resources/prompts/router.st` | `src\main\resources\prompts\router.st` |
| Stop an app: `Ctrl+C` | `Ctrl+C` (answer `Y` to "Terminate batch job?") |
| Starting fresh: copy `06-chatbot-mcp` to `~/Desktop/my-first-chatbot` | copy it to `C:\Users\<you>\Desktop\my-first-chatbot` |

Linux: same commands as macOS. Save the `.st` files as UTF-8 (VS Code's default).

## Explorer tree after this episode (VS Code Explorer, folder `my-first-chatbot`)
Build output (`target/`, `node_modules/`) not shown.
```
my-first-chatbot
├── cafe-mcp-server                                   ← MCP server, port 8081
│   ├── requests/ (5 JSON files, episode 6)
│   ├── src/main/java/com/hereandnowai/cafe_mcp_server
│   │   ├── CafeMcpServerApplication.java
│   │   └── CafeTools.java                            (changed: step 12, "Already sent")
│   ├── src/main/resources/application.properties
│   └── pom.xml, mvnw, mvnw.cmd, HELP.md, .gitignore, .gitattributes, .mvn/
├── spring-ai-chat                                    ← Chai, port 8080
│   ├── src
│   │   ├── main
│   │   │   ├── java/com/hereandnowai/spring_ai_chat
│   │   │   │   ├── ChaiAgent.java                    (new: steps 4-11)
│   │   │   │   ├── ChatController.java               (changed: step 6, much shorter)
│   │   │   │   ├── HandbookLoader.java               (unchanged)
│   │   │   │   ├── Quiz.java, QuizQuestion.java, Recipe.java (unchanged)
│   │   │   │   └── SpringAiChatApplication.java
│   │   │   └── resources
│   │   │       ├── docs                              (unchanged)
│   │   │       ├── prompts
│   │   │       │   ├── handbook.st                   (unchanged)
│   │   │       │   ├── planner.st                    (new: step 7)
│   │   │       │   ├── quiz.st                       (unchanged)
│   │   │       │   ├── reviewer.st                   (new: step 10)
│   │   │       │   ├── router.st                     (new: step 5)
│   │   │       │   └── tutor.st                      (unchanged)
│   │   │       ├── static, templates
│   │   │       └── application.properties            (changed: step 12)
│   │   └── test/java/com/hereandnowai/spring_ai_chat/SpringAiChatApplicationTests.java
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   └── pom.xml                                       (unchanged)
└── chat-ui                                           (unchanged)
```
Tests: `./mvnw test` in `spring-ai-chat` starts the whole app (PostgreSQL, Ollama and the MCP server must run; 1 test, passed: 44.8 s on the busy machine). Episode 8 adds
real tests.

## How the tests were run (for re-runs)
- Java 21 (`JAVA_HOME`), PostgreSQL 18 on port 5433, Ollama running; `cafe-mcp-server` started first, then Chai.
- Questions: `curl -sN "http://localhost:8080/stream?q=…&chatId=…"` with `-w '%{time_starttransfer} %{time_total}'`. The answers include the
  agent's progress lines exactly as the chat page shows them.
- Routes, plans, step results and checks: the `AGENT …` lines in Chai's log; tool calls: `TOOL CALLED` in the server's log.
- Prompt variants of the planner and the checker were tested one at a time (output.txt, "What we tried").
- All apps stopped at the end (ports 8080 and 8081 free) and `ollama stop qwen3.5:4b`.
