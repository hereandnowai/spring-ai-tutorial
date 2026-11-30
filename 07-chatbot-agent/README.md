# Spring AI Tutorial, Episode 7 of 10: Your Java AI Chatbot Becomes an Agent (Routing, Planning, Self-Checking)

**HERE AND NOW AI** · *AI is Good* · class handout

Episode 7 of 10 of **Spring AI for Java Developers** on the [HERE AND NOW AI YouTube channel](https://youtube.com/@hereandnow_ai).
This episode **continues the chatbot from episodes 1 to 6** (same `my-first-chatbot` folder: Chai, the café's MCP server and the
chat page). Until now Chai did the same thing for every message: one model call with everything switched on (memory, handbook,
tools). That works for one question at a time, but a request where one part depends on another ("if I am on that shift, book
the day off"), or a follow-up late in a long chat, often went wrong. Today Chai becomes a small **agent**: it **routes** each message, **plans** bigger requests step by step, **acts** with the
café tools, and **checks its own answer** before you see it. Still CPU-friendly, still **on your own laptop**: no API key, no bill.

```
 message ─► 1. ROUTE (one small model call, answer = a Java enum)
              ├─ JAVA        ─► the tutor answers (no handbook, no tools: fast)
              ├─ HANDBOOK    ─► handbook pages (+ tools), as in episode 6
              ├─ CAFE_TOOLS  ─► tools only (no handbook pages in the way)
              └─ TASK        ─► 2. PLAN: split it into its parts (max 3)
                                3. ACT: one step per part, with the MCP tools
                                4. ANSWER from the step results only
                                5. CHECK: does it answer every part, using only the facts? (a Java record of 2 yes/no answers)
                                6. FIX once if the check says no ─► the chat page
```

**Starting fresh?** Copy the episode 6 folder [`06-chatbot-mcp`](../06-chatbot-mcp) from this repo to your Desktop, rename it
`my-first-chatbot`, run `npm install` once inside `chat-ui`, set up PostgreSQL + pgvector as in episode 4, and you're exactly where
episode 7 starts.

**6 parts, 14 steps.** Tick each one as you go.

| Part | Step | |
|---|---|---|
| 1. Where we left off | 1. Recap episodes 1-6 · 2. Open it, start all three, see the problem | ☐ ☐ |
| 2. What an agent is | 3. Workflows and agents: the patterns we use | ☐ |
| 3. Route | 4. Give the agent its own class · 5. The router · 6. The chat page talks to the agent | ☐ ☐ ☐ |
| 4. Plan and act | 7. The planner · 8. Act, one step at a time · 9. Show the plan in the chat page | ☐ ☐ ☐ |
| 5. Check your own work | 10. The checker · 11. Fix it once | ☐ ☐ |
| 6. Limits | 12. Safety limits · 13. The honest scorecard · 14. CPU only | ☐ ☐ ☐ |

Commands are shown for **macOS** first, then **Windows** (and Linux where it differs). More details, the Explorer tree and the reasons
behind our choices: [NOTES.md](NOTES.md). Every result below comes from real runs: [`output.txt`](output.txt).

**What you need** (official download links): **nothing new.** From episodes 1 to 6: Java 21 (Eclipse Temurin)
<https://adoptium.net/temurin/releases/?version=21> · Ollama <https://ollama.com/download> with `qwen3.5:4b` and `nomic-embed-text` ·
VS Code <https://code.visualstudio.com/download> + "Extension Pack for Java" · Node.js (LTS) <https://nodejs.org/en/download> ·
PostgreSQL 18 <https://www.postgresql.org/download/> + pgvector <https://github.com/pgvector/pgvector>. No new library: the agent is plain
Java around the `ChatClient` you know.

> **Tested for real** (Mac, Apple silicon), normally and with the chat model **forced onto the CPU only**: Java 21, Spring Boot
> 4.2.0, Spring AI 2.1.0-M1, Ollama 0.32.13, `qwen3.5:4b`, `nomic-embed-text`, PostgreSQL 18.7 + pgvector 0.8.2, the episode-6 MCP server.
> The Windows and Linux commands are the standard equivalents; we did not run them there.

---

## Part 1. Where we left off

### Step 1. Recap episodes 1-6
- **Episodes 1-3:** a Spring Boot + Spring AI chatbot on Ollama, a React chat page, a job description (`tutor.st`), a quiz, chat memory.
- **Episode 4:** RAG over the Cloudberry Café handbook (PostgreSQL + pgvector). **Episode 5:** four café tools (`@Tool`).
- **Episode 6:** the tools moved into their own **MCP server** (`cafe-mcp-server`, port 8081); Chai is an MCP client.

```
my-first-chatbot/
├── cafe-mcp-server/          ← the MCP server (port 8081): CafeTools.java with 4 @McpTool methods
├── spring-ai-chat/           ← Chai (port 8080)
│   └── src/main/
│       ├── java/com/hereandnowai/spring_ai_chat/
│       │   ├── ChatController.java      ← /stream: memory + handbook + .toolCallbacks(cafeTools)
│       │   └── HandbookLoader.java, Quiz.java, QuizQuestion.java, Recipe.java, SpringAiChatApplication.java
│       └── resources/  docs/, prompts/tutor.st, prompts/handbook.st, prompts/quiz.st, application.properties
└── chat-ui/                  ← the chat page (port 5173)
```

### Step 2. Open it, start all three, see the problem
VS Code → **File → Open Folder…** → `my-first-chatbot`. Ollama and PostgreSQL running, then three terminals:
```bash
# terminal 3: the MCP server first         # Windows: .\mvnw.cmd spring-boot:run
cd cafe-mcp-server && ./mvnw spring-boot:run
# terminal 1: Chai (wait for "Stored 9 chunks")
cd spring-ai-chat && ./mvnw spring-boot:run
# terminal 2: the chat page
cd chat-ui && npm run dev
```
In the chat page (episode 6 code), a request with **two parts**:
"I'm Emma. Please book Friday 18 December off for me and tell me who works the closing shift that day."
Requests with two **independent** parts work: "I'm Emma. Please book Friday 18 December off for me and tell me who works the
closing shift that day." → booked and answered, 9 of 9 in 3 to 7 seconds (the model asks for both tools at once). Now a request where
**one part depends on another**:

"I'm Emma. Am I on the closing shift on Friday 18 December? If I am, book that day off for me, and tell me today's special." →
*"Yes, you are on the closing shift on Friday 18 December. I have booked your day off for you. Today's special is cloudberry pancakes
and a maple flat white."* Now look at terminal 3 (the MCP server):
```
TOOL CALLED: whoIsOnShift(day=Friday 18 December)
TOOL CALLED: todaysSpecials()
```
**No `requestLeave`.** Nothing was booked. The model asked for the tools it could ask for at once, and then *said* it had done the
rest. In our test of 9 such requests ("if I am…", "if that's refused, book the earliest day instead", "if that works, also…"), the
episode-6 Chai was right in **3 of 9** and said "I have booked…" without booking **4 times**. Another weakness from episodes 5 and 6:
in a long chat, "And can I have tomorrow off too?" didn't use the tool (0 of 2 in episode 6).

## Part 2. What an agent is

### Step 3. Workflows and agents: the patterns we use
Anthropic's guide "Building effective agents" (<https://www.anthropic.com/engineering/building-effective-agents>) and the Spring AI
reference (<https://docs.spring.io/spring-ai/reference/api/effective-agents.html>) describe a few simple patterns. Two words first:
- A **workflow**: *your code* decides the path, and the model does each step.
- An **agent**: *the model* decides the next step (which tool, when to stop), in a loop.

Chai uses three patterns, each a few lines of Java:
1. **Routing:** a small first call sorts the message (Java? handbook? one café tool? a bigger task?), so each kind gets only what it
   needs. Fewer distractions for a small model (no handbook pages in the way of a tool question).
2. **Orchestrator-workers (plan and act):** the planner splits a bigger request into its parts; a worker does each part with the
   tools (the model decides which tool: that's the agent bit).
3. **Evaluator-optimizer:** a checker looks at the draft answer; if it fails, the writer gets the problem and tries once more.

Plus **safety limits**: at most 3 steps, at most 1 fix, and a cap on tool calls. An agent without limits can loop forever.

## Part 3. Route

### Step 4. Give the agent its own class
New file `src/main/java/com/hereandnowai/spring_ai_chat/ChaiAgent.java`
([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChaiAgent.java)). It is a `@Service` and gets everything
`/stream` used before: the `ChatClient.Builder`, the `ChatMemory`, the `VectorStore`, the MCP tools and the prompt files. The memory
advisor and the handbook advisor **move** here from `ChatController` (same code as episodes 3-6).
```java
@Service
public class ChaiAgent {
    private static final int MAX_STEPS = 3;   // safety limit: a plan never has more steps
    private static final int MAX_FIXES = 1;   // safety limit: fix an answer at most once

    // The four routes, and the router's decision as a Java object (structured output, like the quiz)
    public enum Route { JAVA, HANDBOOK, CAFE_TOOLS, TASK }
    public record RouteDecision(Route route, String reason) {}
    public record Plan(List<String> steps) {}
    public record Review(boolean answersEveryPart, boolean onlyUsesFacts, String problem) {
        boolean pass() { return answersEveryPart && onlyUsesFacts; }   // Java decides: both checks must say yes
    }

    public ChaiAgent(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
            ToolCallbackProvider cafeTools,
            @Value("classpath:/prompts/handbook.st") Resource handbookPrompt,
            @Value("classpath:/prompts/tutor.st") Resource tutorPrompt,
            @Value("classpath:/prompts/router.st") Resource routerPrompt,
            @Value("classpath:/prompts/planner.st") Resource plannerPrompt,
            @Value("classpath:/prompts/reviewer.st") Resource reviewerPrompt) {
        // ... memory advisor and handbook advisor: the same code as in episode 6 ...
    }
```

### Step 5. The router
New file `src/main/resources/prompts/router.st`:
```
You sort the messages that Chai receives. Chai is a Java tutor that also helps the team of Cloudberry Café.
Pick exactly one route for the new message:
JAVA: a question about Java or programming, or small talk.
HANDBOOK: a question about the café's rules, policies, perks or people: leave policy, sick leave, breaks, Wi-Fi, lost and found, Pepper the cat.
CAFE_TOOLS: ONE live thing: today's date or time, today's specials, who works a shift on a day, or ONE leave request.
TASK: a request with two or more different things to look up or do, for example "book a day off and tell me who covers that shift".
Use the earlier messages to understand follow-ups such as "and tomorrow too?".
Give the route and a short reason.
```
And in `ChaiAgent`:
```java
    public Flux<String> answer(String question, String level, String chatId) {
        String history = history(chatId);
        RouteDecision decision = route(question, history);                        // 1. ROUTE
        log.info("AGENT route={} because: {}", decision.route(), decision.reason());
        return switch (decision.route()) {
            case JAVA -> reply(question, level, chatId, false, false);            // tutor only: fast
            case HANDBOOK -> reply(question, level, chatId, true, true);          // handbook pages (+ tools, as in episode 6)
            case CAFE_TOOLS -> reply(question, level, chatId, false, true);       // tools only: no pages in the way
            case TASK -> task(question, level, chatId, history);                  // plan, act, answer, check
        };
    }

    // 1. ROUTE: one small model call; the answer comes back as a RouteDecision object
    RouteDecision route(String question, String history) {
        RouteDecision decision = chatClient.prompt()
                .system(routerPrompt)
                .user("Earlier messages in this chat:\n" + history + "\n\nNew message: " + question)
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call()
                .entity(RouteDecision.class);
        if (decision == null || decision.route() == null) {
            return new RouteDecision(Route.HANDBOOK, "no clear route, so the episode-6 way: handbook + tools");
        }
        return decision;
    }
```
- `.entity(RouteDecision.class)` with `ENABLE_NATIVE_STRUCTURED_OUTPUT`: the same trick as the quiz in episode 2. Ollama is told the
  exact JSON shape (`route` must be one of the 4 enum names), and Spring AI turns the reply into a Java object. **The switch is Java**:
  the model only picks a label.
- `history(chatId)` turns the last 6 messages of the chat memory into plain text, so the router understands "and tomorrow too?".
- `reply(…)` is episode 6's `/stream` code with two switches (`useHandbook`, `useTools`), so each route gets only what it needs.

### Step 6. The chat page talks to the agent
`ChatController.java` gets much shorter: the constructor takes the agent, and `/stream` hands every message to it
([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChatController.java)):
```java
    public ChatController(ChatClient.Builder builder, ChaiAgent agent) {
        this.chatClient = builder.build();
        this.agent = agent;
    }

    @GetMapping("/stream")
    public Flux<String> stream(@RequestParam String q,
            @RequestParam(defaultValue = "complete beginner") String level,
            @RequestParam(defaultValue = "default") String chatId) {
        return agent.answer(q, level, chatId);
    }
```
`/chat`, `/recipe` and `/quiz` stay. The chat page (`App.jsx`) doesn't change: same address, same stream.
Restart Chai and ask a few things; terminal 1 now shows the route of every message:
```
AGENT route=JAVA because: The user is asking a direct technical question about a specific Java feature, which falls under the category of programming questions.
AGENT route=HANDBOOK because: The user is asking about specific company rules (leave policy).
AGENT route=CAFE_TOOLS because: The user is asking about the specific staff member responsible for closing, which is information regarding who works a shift. …
```
(our log; the reasons are the model's own words). In our runs the router picked the right route for **16 of 16** single questions.

## Part 4. Plan and act

### Step 7. The planner
New file `src/main/resources/prompts/planner.st`:
```
You plan the work for Chai at Cloudberry Café.
Split the request into its separate parts: one part for each thing the person asks for, in the same order, at most 3 parts.
Copy each part in the person's own words. Don't add anything, don't leave anything out, and don't answer it.
An introduction such as "I'm Emma" or "My name is Noah" is not a part.
```
```java
    // 2. PLAN: the model splits the request into its parts, one step per part (structured output: a Plan object)
    Plan plan(String question, String history) {
        Plan plan = chatClient.prompt()
                .system(plannerPrompt)
                .user("Earlier messages in this chat:\n" + history + "\n\nRequest: " + question)
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call()
                .entity(Plan.class);
        if (plan == null || plan.steps() == null || plan.steps().isEmpty()) {
            return new Plan(List.of(question));   // no plan? then the whole request is one step
        }
        return plan;
    }
```
**Why "split it into parts" and not "make a plan"?** Our first planner listed the tools ("check the date, get the specials, check a shift,
send a leave request") and asked for a plan: the small model copied that list into almost every plan, added steps nobody asked
for, and twice left out a part (then the answer invented it: "Monday is when Sarah opens the café"). Splitting a sentence into its
parts is a much easier job for a 4B model, and the worker (step 8) picks the tool.

### Step 8. Act, one step at a time
```java
    // 3. ACT: one step, with the café tools (the model may call one or more tools for it)
    private String act(String question, String history, String step, List<String> resultsSoFar) {
        return chatClient.prompt()
                .system("""
                        You are Chai's helper at Cloudberry Café. Do exactly ONE step of a bigger request with your tools.
                        Call the tool that the step needs. Then report what the tool said in one short sentence.
                        Copy names, days and numbers exactly from the tool result. If a tool refused, say it was refused and why.""")
                .user("The whole request: " + question
                        + "\nEarlier messages in this chat:\n" + history
                        + "\nResults so far:\n" + String.join("\n", resultsSoFar)
                        + "\n\nDo this step now: " + step)
                .toolCallbacks(cafeTools)
                .call()
                .content();
    }
```
The worker sees the whole request (for the name: "I'm Emma"), the earlier messages, and the results so far (for "that day"). It
decides which MCP tool to call. Each result is kept in a list: the **facts** for the answer.

### Step 9. Show the plan in the chat page
`task(…)` runs the steps and sends progress lines to the chat page while it works. `Flux.create` gives us a `sink`: everything we
send with `sink.next(…)` appears in the answer bubble straight away.
```java
    private Flux<String> task(String question, String level, String chatId, String history) {
        return Flux.<String>create(sink -> {
            Plan plan = plan(question, history);                                  // 2. PLAN
            List<String> steps = plan.steps().stream().limit(MAX_STEPS).toList();
            // ... sink.next("Plan:\n1. …\n2. …\n\n") ...
            List<String> results = new ArrayList<>();                             // 3. ACT, one step at a time
            for (int i = 0; i < steps.size(); i++) {
                String result = act(question, history, steps.get(i), results);
                results.add("Step " + (i + 1) + " (" + steps.get(i) + "): " + result);
                sink.next("Step " + (i + 1) + " done.\n");
            }
            String draft = write(question, level, results, null);                // 4. ANSWER
            // ... 5. CHECK and 6. FIX: Part 5 ...
            sink.next(draft);
            // remember the question and the final answer, like the memory advisor does for the other routes
            chatMemory.add(chatId, List.of(new UserMessage(question), new AssistantMessage(draft)));
            sink.complete();
        }).subscribeOn(Schedulers.boundedElastic());   // the steps wait for the model: run them off the web thread
    }
```
`write(…)` asks the tutor (`tutor.st`) for the reply, with the results as "the only facts you may use", and "No Java code" (a café
answer once came with a made-up Java method). The memory gets only your question and the final answer, not the plan.

## Part 5. Check your own work

### Step 10. The checker
New file `src/main/resources/prompts/reviewer.st`:
```
You check an answer before Chai sends it. You get the request, the facts from the café tools, and the answer.
answersEveryPart: true if the answer replies to every part of the request.
onlyUsesFacts: true if every name, day, time and result in the answer is also in the facts. False if the answer says a request was sent or booked but the facts say it was refused or don't mention it.
problem: if one of them is false, one short sentence (at most 20 words) that says what to fix. Otherwise leave it empty.
```
```java
    // 5. CHECK: a second look at the answer (structured output: a Review object)
    Review review(String question, List<String> results, String answer) {
        Review review = chatClient.prompt()
                .system(reviewerPrompt)
                .user("Request: " + question + "\n\nFacts from the tools:\n" + String.join("\n", results)
                        + "\n\nAnswer to check:\n" + answer)
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call()
                .entity(Review.class);
        return review != null ? review : new Review(true, true, "");
    }
```
**Two yes/no questions, and Java decides** (`pass()` in the record). We tried two other checkers first: a free "pass or fail" passed
answers with invented facts; "list all the problems" made the model write a page of doubts (one check took over a minute) and flag
problems that weren't there.

### Step 11. Fix it once
```java
            for (int fix = 0; fix <= MAX_FIXES; fix++) {
                Review review = review(question, results, draft);                 // 5. CHECK
                if (review.pass()) {
                    sink.next("Checked: OK.\n\n");
                    break;
                }
                if (fix == MAX_FIXES) {
                    sink.next("Checked: still not sure, please double-check.\n\n");
                    break;
                }
                sink.next("Checked: fixing: " + review.problem() + "\n");
                draft = write(question, level, results, review.problem());       // 6. FIX (optimizer)
            }
```
Restart Chai and try the request from step 2 again:
"I'm James. Book tomorrow off for me. If that's refused, book the earliest day I'm allowed instead, and tell me who opens that day."
```
Plan:
1. Book tomorrow off for me.
2. If that is refused, book the earliest day I am allowed instead.
3. Tell me who opens that day.

Step 1 done.
Step 2 done.
Step 3 done.
Checked: OK.

James, your leave for tomorrow was refused because you must wait two weeks. I have sent a new request for Saturday 12 December
2026. Noah and Ava will open the café on that day.
```
Terminal 3 shows the steps really happened, in order: `requestLeave(name=James, day=tomorrow)` (refused: too soon, earliest
12 December) → `whoIsOnShift(day=Saturday 12 December 2026)` → `requestLeave(name=James, day=2026-12-12)` (sent). About 22 seconds
(the episode-6 answer took 9 seconds, and booked nothing).

## Part 6. Limits

### Step 12. Safety limits
An agent decides things in a loop, so it needs brakes:
- `MAX_STEPS = 3` (a plan is cut after 3 steps) and `MAX_FIXES = 1` (one second try, then "please double-check").
- A cap on tool calls per answer, in `spring-ai-chat/src/main/resources/application.properties`:
```properties
# Agent safety net (episode 7): at most 6 tool calls in one answer. Then the model gets an error message instead of the tool.
spring.ai.tools.limits.max-total-tool-calls=6
spring.ai.tools.limits.on-limit-exceeded=return-error-response
```
  We checked it with a limit of 1 (`-Dspring-boot.run.arguments=--spring.ai.tools.limits.max-total-tool-calls=1`): "What's today's
  special, and who is on the closing shift today?" → only `todaysSpecials()` ran; *"Today's special is cloudberry pancakes with a maple
  flat white. I'm sorry, I couldn't find out who is on the closing shift right now."* (2 of 2). With the default `throw`, the whole
  answer would fail instead.
- **Actions must be safe to repeat.** In one full test run the agent sent the same leave request twice in 2 of 14 tasks (a plan with the
  booking twice; "My name is Emma" turned into a step that also booked). The fix is on the server, in Java: `requestLeave` checks for an
  earlier request with the same name and day ([full file](cafe-mcp-server/src/main/java/com/hereandnowai/cafe_mcp_server/CafeTools.java)):
```java
        for (String request : leaveRequests) {                        // 4. episode 7: asked twice? (agents repeat steps)
            if (request.endsWith(" " + name.trim() + " " + date)) {
                return "Already sent: leave request " + request.substring(0, 7) + " for " + name.trim() + " on "
                        + date.format(NICE) + ". No new request was made.";
            }
        }
```
- Every action still goes through Java's rules on the MCP server (team names, the 2-week rule), and a person (Olivia) approves leave.

### Step 13. The honest scorecard
All from real runs (normal mode; details in `output.txt`). "Right" means the right tools really ran (server log) **and** the answer said so.

| Test | Episode 6 (one call with tools) | Episode 7 (agent) |
|---|---|---|
| Single questions (Java, handbook, rota, specials, one leave request) | right | 16 of 16, router right 16 of 16 |
| Two **independent** parts ("book … and tell me …") | 9 of 9, done in 3-7 s | 26 of 28, done in 7-26 s: the plan is overkill here |
| One part **depends** on another ("if …", "instead", "if that works") | 3 of 9; said "booked" without booking 4 times | 7 of 9; 1 false "booked" (the router chose `CAFE_TOOLS`), 1 booking although "if I am" was false |
| Long chat: "And can I have tomorrow off too?" | 0 of 2 (episode 5: 1 of 4) | 7 of 7 |
| Same request sent twice | | 2 of 14 tasks → fixed in Java ("Already sent") |
| Checker | | asked for a fix in 15 of 50 tasks: some real (a missing name, a wrong date), some wrong (it made 2 answers worse) |
| Time to first words (simple routes) | 1.6-6.6 s | 1.9-8.6 s (the router costs 1.5-2.5 s) |

**The lessons:**
1. An agent is not automatically better. Here it is slower on simple requests and better on requests where steps depend on each other.
2. A small model makes a small checker: it catches some mistakes and invents others. Keep the loop short and say "please double-check".
3. Java does what must be exact: the route switch, the limits, the leave rules, and "don't book twice".

### Step 14. CPU only
```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0
# PowerShell: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"
```
`ollama ps` shows `qwen3.5:4b … 100% CPU`. **Our honest result:** we could only measure one question, while the same Mac was busy
rendering videos (load average 79 to 100): "Who closes on Friday?" → *"Emma and Lucas close on Friday."* (right), first words after
**408 s**, the router alone took 4 minutes. That number says more about the busy machine than about Chai, so we stopped there.

What you can expect from the call counts (episode 6 measured a tool answer at about 21 to 32 s on the CPU of a quiet machine):
a simple route is the router + one answer (roughly 30 to 45 s on a CPU); a task is 5 to 9 model calls (several minutes). On a
CPU-only laptop, use the agent for real multi-step requests and keep simple questions simple, or give the router a smaller model
(Going further).

**You built an agent: it routes, plans, acts and checks its own work.**

---

## What changed today
- **New:** `ChaiAgent.java` (route, plan, act, answer, check, fix), `prompts/router.st`, `prompts/planner.st`, `prompts/reviewer.st`
- **Changed:** `ChatController.java` (much shorter: `/stream` calls the agent; memory, handbook and tools moved to `ChaiAgent`),
  `application.properties` (+2 lines: the tool-call limit)
- **Unchanged:** `cafe-mcp-server` (all of it), `tutor.st`, `handbook.st`, `quiz.st`, `HandbookLoader.java`, `docs/`, `pom.xml`, `chat-ui`

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `No qualifying bean of type 'ChaiAgent'` | `@Service` missing | add `@Service` on `ChaiAgent` |
| `class path resource [prompts/router.st] cannot be opened` | file missing or misspelled | `src/main/resources/prompts/router.st` (also `planner.st`, `reviewer.st`) |
| Every message goes to the same route | the router prompt is unclear for your messages | look at the `AGENT route=… because: …` lines; improve `router.st` |
| A task answer invents something | the plan missed a part, or the checker missed it | look at the `AGENT plan:` and `AGENT check` lines; this is a small model (step 13) |
| The chat page shows "Plan: …" and waits | each step is a model call | normal: a task needs 5-7 calls; slower on a CPU |
| `IllegalStateException … tool call limit` in the log | `on-limit-exceeded` left at the default `throw` | `return-error-response` (step 12) |
| `Client failed to initialize by explicit API call` | the MCP server isn't running | start `cafe-mcp-server` first (episode 6) |
| Two `ERROR` lines with `Exception while tool calling` | the MCP server was stopped or restarted | start it; ask again (episode 6, step 13) |

## Class exercises
1. Add a fifth route `SMALL_TALK` ("Hi!", "Thanks!") that answers without any tools or handbook. What do you change? (The enum,
   `router.st`, one `case`.)
2. Ask "I'm Emma. What's today's special, who opens tomorrow, and please book 22 December off." Which route? How many steps? Then
   ask for 4 things at once. What does `MAX_STEPS` do?
3. Set `MAX_FIXES = 0`. Which answers change? Then 2: how much slower are tasks?
4. Put the free "pass or fail" checker back (`record Review(boolean pass, String feedback)`) and compare on 5 tasks.
5. Show the step results in the chat page instead of "Step 1 done." (`sink.next("Step 1: " + result)`). Is it clearer, or too much?

## Going further
- **More patterns:** chaining (fixed steps, one after another) and parallelization (several calls at once, e.g. one per part with
  `Flux.merge`) are the other two workflows in the guide; the Spring AI examples repo has all five in Java:
  <https://github.com/spring-projects/spring-ai-examples/tree/main/agentic-patterns>.
- **A bigger model** plans and checks much better: try `spring.ai.ollama.chat.model=qwen3.5:9b` if your laptop has the memory.
- **Different models per role:** a small, fast model for routing; a stronger one for planning and checking (two `ChatClient`s).
- **Human in the loop:** for actions that matter, stop after the plan and ask "Shall I do this?" before acting.

## Next episode
Chai has many moving parts now: a router, a planner, a checker, tools on another server. How do you know it still works after a
change, and how fast it is, and what it costs in tokens? In the next episode we **test** Chai (fast unit tests without a model, a real
test with Ollama, and AI evaluators) and **observe** it with Spring Boot Actuator and Micrometer.

## Sources (official pages)
- Spring AI reference, Building Effective Agents (agentic patterns in Spring AI): <https://docs.spring.io/spring-ai/reference/api/effective-agents.html>
- Anthropic, "Building effective agents" (Dec 2024): <https://www.anthropic.com/engineering/building-effective-agents>
- Spring AI examples, agentic patterns: <https://github.com/spring-projects/spring-ai-examples/tree/main/agentic-patterns>
- Spring AI reference, structured output (`entity(...)`, native structured output): <https://docs.spring.io/spring-ai/reference/api/structured-output-converter.html>
- Spring AI reference, tool calling (tool call limits): <https://docs.spring.io/spring-ai/reference/api/tools.html>

## Links
- Website: <https://hereandnowai.com> · YouTube: <https://youtube.com/@hereandnow_ai>
- Code (MIT): <https://github.com/hereandnowai/spring-ai-tutorial> (folder `07-chatbot-agent`)

Spring is a trademark of Broadcom Inc. and/or its subsidiaries. Java is a trademark of Oracle. PostgreSQL is a trademark of the
PostgreSQL Community Association. Other names are trademarks of their owners. HERE AND NOW AI is not affiliated with them.
