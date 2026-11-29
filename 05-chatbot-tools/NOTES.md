# Notes: Spring AI episode 5 of 10 (Chai uses tools)

Extra details for the episode: versions, choices we made after testing, the honest numbers, Windows and Linux commands and the
project tree. Real outputs and timings: [`output.txt`](output.txt). The class handout is [`README.md`](README.md).

## Versions used
| Tool | Version |
|---|---|
| Java | 21 (our test: OpenJDK 21.0.10, Homebrew build; episode 1 installed Eclipse Temurin 21; any Java 21 works) |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0-M1, as start.spring.io wrote it into `pom.xml` in episode 1 |
| New libraries | **none**: `@Tool`, `@ToolParam` (`spring-ai-model`) and `.tools(...)` (`spring-ai-client-chat`) come with `spring-ai-starter-model-ollama` |
| Ollama / chat model | 0.32.13 / `qwen3.5:4b` (`think=false`, `num-ctx=8192`, `temperature=0.7`, all unchanged from episode 1). Ollama lists `qwen3.5` with the "tools" capability |
| Embedding model | `nomic-embed-text` (episode 4) |
| PostgreSQL / pgvector | 18.7 (Homebrew, port 5433) / 0.8.2, database `chai` (episode 4, unchanged) |
| Node.js / Vite / React | v26.13.0 / 8.3.8 / 19.3.1 (the chat page does not change) |
| Ports | 8080 (Spring), 5173 (Vite), 5433 (PostgreSQL), 11434 (Ollama) |

## What each step changes (the files here are the finished state after step 14)
- Steps 1–3: nothing (recap, open the folder, the idea).
- Step 4: new `src/main/java/com/hereandnowai/spring_ai_chat/CafeTools.java`: `@Component` class, logger, tool 1 `currentDateTime()`.
- Step 5: `CafeTools.java`: the `specials` and `rota` maps, tool 2 `todaysSpecials()`, tool 3 `whoIsOnShift(@ToolParam String day)`
  (+ the helper `toDayOfWeek`, and the `NICE` date format).
- Step 6: `CafeTools.java`: the `team` set, the `leaveRequests` list, tool 4 `requestLeave(name, day)` with 4 checks, the helpers
  `toDate` and `formatter`.
- Step 7: `ChatController.java`: field `CafeTools cafeTools`, a fourth constructor parameter `CafeTools cafeTools`,
  `this.cafeTools = cafeTools;`, and `.tools(cafeTools)` in `/stream` after the `CONVERSATION_ID` line.
- Step 8: run, watch `TOOL CALLED` lines.
- Step 9: `prompts/tutor.st`: 3 new lines at the end.
- Step 10: new `prompts/handbook.st`; `ChatController.java`: a fifth constructor parameter
  `@Value("classpath:/prompts/handbook.st") Resource handbookPrompt`, `.promptTemplate(new PromptTemplate(handbookPrompt))` in the
  `ContextualQueryAugmenter` builder, import `org.springframework.ai.chat.prompt.PromptTemplate`.
- Steps 11–14: no code; tests in the chat page (or with curl on `/stream`), CPU-only run.
- Restart the Spring app (`Ctrl+C`, `./mvnw spring-boot:run`) after each Java or `.st` change; the chat page (Vite) keeps running.

## Choices we made after testing (deviations from the plan)
1. **Four tools, one class.** Planned: today's specials, opening hours, check a shift, current date-time. Opening hours are already
   in the handbook (episode 4 answers them), so the fourth tool became the **action** the episode-4 cliffhanger asked for:
   `requestLeave` (book a day off). Exercise 1 adds `isCafeOpenNow()`.
2. **Tools only on `/stream`.** The chat page uses `/stream`; `/chat`, `/recipe`, `/quiz` stay as in episodes 1–2.
3. **The model gives the day "as the person said it"; Java parses it.** First version: `date` as `YYYY-MM-DD`. The model guessed the
   year 2024 (twice in 2 tries) or skipped the tool and judged the 2-week rule itself, wrongly ("December 22nd is less than two weeks
   away" on 28 November). With `toDate` in Java ("tomorrow", "next Friday", "22 December", "Tuesday, December 22nd", "2026-12-22";
   no year = the next one to come) the model needs no date maths. Two parser gaps showed up in testing and were fixed in Java:
   "Saturday 12 December 2026" and `whoIsOnShift("22 December")`.
4. **Java checks the name.** With no name given, the model filled in `name=Chai` (its own name; 4 of 4 + 4 of 4) or `name=You`. A
   `team` set in `requestLeave` refuses unknown names with "Ask the person for their first name.", and Chai then asked for it every time.
5. **`handbook.st` (our own RAG wording).** Spring AI 2.1.0-M1's default `ContextualQueryAugmenter` text says "Given the context
   information and no prior knowledge, answer the query… If the answer is not in the context, just say that you don't know." Shift and
   leave questions retrieve handbook pages (score ≥ 0.5), so the model was told to answer only from the pages: the rota question failed
   3 of 4 in long chats. Our wording keeps the same structure (`{context}`, `{query}`, "say that you don't know") and adds "with these
   pages and your tools". It is passed as a constructor parameter because the advisor is built in the constructor (field injection of
   `@Value` happens after the constructor).
6. **Three lines in `tutor.st`**, each for a failure we saw: asking permission ("Would you like me to call the function?"), writing text
   before the tool call, and saying "sent"/"approved" without calling `requestLeave`. Plus "To book a day off, always call
   requestLeave" (booking 4 of 6 → 8 of 8). We tried other wordings (see `output.txt`, "What we tried"): "write your answer only after
   you have its result" made it worse (2 of 4: it asked "please confirm"), so we reverted.
7. **Temperature stays 0.7.** At 0.2 the booking was sent in 3 of 6 (0.7: 6 of 6 with the same prompt), so we didn't change
   `application.properties`.
8. **The description is the interface.** "This tool checks the leave rules itself, so always call it; never decide the rules yourself."
   in the `@Tool` description raised the booking from 2 of 4 to 6 of 6.
9. **Tools return messages, never throw.** A wrong argument returns "Refused: …" or "Unknown day …"; the model reads it and can recover
   (ask for the name, suggest the earliest day).
10. **Leave requests are kept in a list in memory** (`CopyOnWriteArrayList`): no new table for one demo; a restart empties it. The request
    still "goes to Olivia" for approval (a human in the loop).

## Honest numbers (details in output.txt)
- Episode 4 code: the date, specials, rota: didn't know 3 of 3 each (one invented "today is December 22nd"); booking: couldn't, 3 of 3.
- Step 8 (tools, episode-4 prompts): single questions in new chats 16 of 16 right. Long chats: rota from the handbook instead of the tool
  3 of 4, booking 3 of 4, "tomorrow too" 0 of 4. "Can I have tomorrow off?": tool used 4 of 8.
- Final code, normal mode: single questions 16 of 16 (date, specials, rota, two tools in one question). Long chats: specials 4/4, rota
  4/4, booking 4/4; the follow-up "And can I have tomorrow off too?" right only 1 of 4 (and once the model tried to book
  "Saturday 12 December 2026" by itself). Memory + tools (name from the first message): 6 of 6. Hook question: 4 of 4. "Can I have
  tomorrow off?": refused by Java 4 of 4 (an earlier run with the same prompts: tool used 7 of 8). No name: model filled in "Chai" 4 of
  4, Java refused, Chai asked for the name, then sent 4 of 4. Java/handbook questions: 6 of 6 right, no tool called.
- Small wording slips stay: "only three days away" (6), "at least a month in advance" (2 weeks), "on a Saturday" (22 Dec is a Tuesday),
  an unrelated handbook tip ("ask Noah for the gate code") in 2 of 4 hook answers.
- Speed, normal: first words 0.45–6.7 s (a tool question needs two model turns; the extra time is mostly the second turn).
- Speed, chat model on the CPU only: first words 4.6–32 s, done 6.8–55 s for tool questions; 8.4 s for a question without a tool
  (episode 4: 7.7–12.6 s). The first question after a start: 22 s (model load).
- Failures on CPU (7 tool answers): 1 invented answer without a tool call ("Croque Monsieur and Chai Latte"), 1 "I've sent the request"
  with no `requestLeave` call. **Trust the log, not the words.**
- Text before a tool call (e.g. "I will send the request now.") appears in some answers and is glued to the answer in the stream
  ("…now.Your leave request…"). Final prompts: 1 of 16 single questions, more often on CPU (2 of 2 Liam answers).
- Another project used the same Ollama at times during our runs; a few times may be a little high.

## Things to know
- **How Spring AI 2.1.0-M1 runs the loop:** `ChatClient` has a built-in tool-calling advisor (`ToolCallingAdvisor`, order
  `HIGHEST_PRECEDENCE + 300`, inside the memory advisor). It sends the tool definitions, sees the model's tool call, runs the method
  (`ToolCallingManager`), sends the result back, and repeats until the model writes an answer. For streaming, the chunks of every
  model turn are passed on, which is why text written before a tool call shows up in the chat page.
- **The memory stores your question and Chai's final answer**, not the tool calls (the memory advisor sits outside the tool loop).
- **Parallel tool calls:** for "today's special and who is closing" the model asked for both tools in one turn (same millisecond in the log).
- **Extra tool calls:** in long chats the model sometimes calls tools for earlier questions again (e.g. `todaysSpecials` while booking).
  Harmless here (read-only tools), but a reason to make actions safe to repeat or to confirm them.
- **Tool definitions** (name, description, JSON schema) are built from the method by `ToolCallbacks.from(cafeTools)`; output.txt prints them.
- Mac: one harmless red `ERROR … MacOSDnsServerAddressStreamProvider` line at start-up (episode 1).

## Windows equivalents
Not run on Windows (no Windows machine); these are the standard equivalents.

| macOS / Linux | Windows (PowerShell) |
|---|---|
| `cd spring-ai-chat` then `./mvnw spring-boot:run` | `cd spring-ai-chat` then `.\mvnw.cmd spring-boot:run` (Command Prompt: `mvnw spring-boot:run`) |
| CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"` |
| `cd chat-ui` then `npm run dev` | same (`npm.cmd run dev` if PowerShell says running scripts is disabled) |
| `src/main/java/com/hereandnowai/spring_ai_chat/CafeTools.java` | `src\main\java\com\hereandnowai\spring_ai_chat\CafeTools.java` |
| `src/main/resources/prompts/handbook.st` | `src\main\resources\prompts\handbook.st` |
| `curl "localhost:8080/stream?q=What%20are%20today%27s%20specials%3F&chatId=test1"` | `curl.exe "localhost:8080/stream?q=What%20are%20today%27s%20specials%3F&chatId=test1"` |
| `ollama ps`, `ollama stop qwen3.5:4b` | same |
| Stop an app: `Ctrl+C` | `Ctrl+C` (answer `Y` to "Terminate batch job?") |
| Starting fresh: copy `04-chatbot-documents` to `~/Desktop/my-first-chatbot` | copy it to `C:\Users\<you>\Desktop\my-first-chatbot` |

Linux: same commands as macOS. PostgreSQL + pgvector setup: episode 4 (`04-chatbot-documents/README.md`, steps 5–7).
**Save `.st` files as UTF-8** (VS Code's default): `handbook.st` and `tutor.st` contain "Café".

## Explorer tree after this episode (VS Code Explorer, folder `my-first-chatbot`)
Build output (`spring-ai-chat/target/`, `chat-ui/node_modules/`) not shown. VS Code shows `com/hereandnowai/spring_ai_chat` on one
line (compact folders).
```
my-first-chatbot
├── spring-ai-chat
│   ├── .mvn/wrapper/maven-wrapper.properties
│   ├── src
│   │   ├── main
│   │   │   ├── java/com/hereandnowai/spring_ai_chat
│   │   │   │   ├── CafeTools.java                   (new: steps 4-6)
│   │   │   │   ├── ChatController.java              (changed: steps 7 and 10)
│   │   │   │   ├── HandbookLoader.java              (unchanged, episode 4)
│   │   │   │   ├── Quiz.java                        (unchanged)
│   │   │   │   ├── QuizQuestion.java                (unchanged)
│   │   │   │   ├── Recipe.java                      (unchanged)
│   │   │   │   └── SpringAiChatApplication.java
│   │   │   └── resources
│   │   │       ├── docs                             (unchanged: cafe-faq.md, leave-policy.md, shifts-and-breaks.md, staff-perks.md)
│   │   │       ├── prompts
│   │   │       │   ├── handbook.st                  (new: step 10)
│   │   │       │   ├── quiz.st                      (unchanged)
│   │   │       │   └── tutor.st                     (changed: step 9)
│   │   │       ├── static, templates
│   │   │       └── application.properties           (unchanged)
│   │   └── test/java/com/hereandnowai/spring_ai_chat/SpringAiChatApplicationTests.java
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   └── pom.xml                                       (unchanged)
└── chat-ui                                           (unchanged)
    ├── public, src/assets, src/App.css, src/index.css, src/main.jsx, src/App.jsx
    ├── index.html, package.json, package-lock.json, vite.config.js, README.md, .gitignore, .oxlintrc.json
    └── PROMPT.md, PROMPT-2.md
```
Note: `SpringAiChatApplicationTests` starts the whole app, so `./mvnw test` / `./mvnw package` needs PostgreSQL and Ollama running
(1 test, passed, about 10 s).

## How the tests were run (for re-runs)
- Java 21 with `JAVA_HOME` pointed at it (the Mac's own default is Java 25). PostgreSQL 18 on port 5433 and Ollama running.
- App: `./mvnw spring-boot:run [-Dspring-boot.run.arguments=…]`, wait for `Stored 9 chunks`.
- Questions: `curl -sN "http://localhost:8080/stream?q=<url-encoded>&chatId=<id>"` with `-w '%{time_starttransfer} %{time_total}'`
  ("first words" = first bytes of the stream, "done" = stream finished). Same chat id = same conversation; a new id = a new chat.
- Tool calls: the `TOOL CALLED` lines in the app's log.
- Tool definitions and direct calls: `jshell` with `target/classes` and the project's classpath
  (`./mvnw dependency:build-classpath`), no AI involved.
- Prompt variants were tested one at a time by editing `tutor.st` / `handbook.st` / the `@Tool` description and restarting (output.txt,
  "What we tried").
- All apps stopped at the end (port 8080 free) and `ollama stop qwen3.5:4b`.
