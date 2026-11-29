# Spring AI Tutorial, Episode 5 of 10: Your Java AI Chatbot Uses Tools (Tool Calling)

**HERE AND NOW AI** · *AI is Good* · class handout

Episode 5 of 10 of **Spring AI for Java Developers** on the [HERE AND NOW AI YouTube channel](https://youtube.com/@hereandnow_ai).
This episode **continues the chatbot from episodes 1 to 4** (same `my-first-chatbot` folder, same two apps). At the end of
episode 4 we asked Chai "Please book me a day off next Friday.", and it could only *talk* about it: a language model can't look
at a clock, read live data or press a button. Today Chai gets **tools**: plain Java methods that the model may **ask** our app to
run. Chai learns today's date, today's specials and the shift rota, and it **sends leave requests**, while **Java** checks the
rules. Memory (episode 3) and the handbook (episode 4) keep working, in the same chat page, still **on your own laptop**: no API key,
no bill, no graphics card needed.

```
 "Who closes on Friday?"  ─►  Spring AI sends the question + the 4 tool descriptions  ─►  qwen3.5:4b
                                                                                              │  "please call whoIsOnShift(day=Friday)"
                                                                                              ▼
 "Emma and Lucas close on Friday."  ◄──  the model writes the answer  ◄──  Spring AI runs YOUR Java method, sends back the result
                                                                           "Friday: opening shift: Liam and James; closing shift: Emma and Lucas"
```

The tools work for **Cloudberry Café, a made-up coffee shop** (episode 4's handbook): Olivia is the manager, Noah the shift lead,
Sophia the head barista; Emma, Liam, Ava, Ethan, Mia, James and Lucas are on the rota.

**Starting fresh?** Copy the episode 4 folder [`04-chatbot-documents`](../04-chatbot-documents) from this repo to your Desktop,
rename it `my-first-chatbot`, run `npm install` once inside `chat-ui`, set up PostgreSQL + pgvector as in episode 4 (steps 5 to 7),
and you're exactly where episode 5 starts.

**6 parts, 14 steps.** Tick each one as you go.

| Part | Step | |
|---|---|---|
| 1. Where we left off | 1. Recap episodes 1-4 · 2. Open it, check it runs, see the problem | ☐ ☐ |
| 2. How tool calling works | 3. The model asks, Java runs | ☐ |
| 3. Chai's toolbox | 4. A clock for Chai (the first `@Tool`) · 5. Live café data (`@ToolParam`) · 6. An action: book a day off | ☐ ☐ ☐ |
| 4. Give Chai its tools | 7. One line in `/stream` · 8. Run it and watch the log | ☐ ☐ |
| 5. Make it reliable | 9. Tell Chai about its tools · 10. Let the handbook and the tools work together · 11. Test again | ☐ ☐ ☐ |
| 6. Rules and limits | 12. The rules test: Java says no · 13. Still a tutor, still reads the handbook · 14. CPU only, honest numbers | ☐ ☐ ☐ |

Commands are shown for **macOS** first, then **Windows** (and Linux where it differs). More Windows commands, the Explorer
tree and the reasons behind our choices: [NOTES.md](NOTES.md). Every result below comes from real runs: [`output.txt`](output.txt).

**What you need** (official download links): **nothing new today.** From episodes 1 to 4: Java 21 (Eclipse Temurin)
<https://adoptium.net/temurin/releases/?version=21> · Ollama <https://ollama.com/download> with `qwen3.5:4b` and `nomic-embed-text` ·
VS Code <https://code.visualstudio.com/download> + "Extension Pack for Java" · Node.js (LTS) <https://nodejs.org/en/download> ·
PostgreSQL 18 <https://www.postgresql.org/download/> + pgvector <https://github.com/pgvector/pgvector>. No new Maven library either:
tool calling is part of Spring AI's core.

> **Tested for real** (Mac, Apple silicon), normally and with the chat model **forced onto the CPU only**: Java 21, Spring Boot
> 4.2.0, Spring AI 2.1.0-M1, Ollama 0.32.13, `qwen3.5:4b`, `nomic-embed-text`, PostgreSQL 18.7 + pgvector 0.8.2 on port 5433.
> The Windows and Linux commands are the standard equivalents; we did not run them on those systems.

---

## Part 1. Where we left off

### Step 1. Recap episodes 1-4
- **Episode 1:** a laptop ready for AI, a Spring Boot project, `/chat`, `/recipe`, `/stream` and a React chat page.
- **Episode 2:** Chai's job description (`prompts/tutor.st` with a `{level}` blank), the "Explain for" dropdown, a quiz.
- **Episode 3:** a chat memory per conversation (`MessageChatMemoryAdvisor`, a chat id, the **New chat** button).
- **Episode 4:** RAG: the Cloudberry Café handbook in PostgreSQL + pgvector, found by meaning and added to each question.

```
my-first-chatbot/
├── spring-ai-chat/                                  ← the Java app (Spring Boot + Spring AI)
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/hereandnowai/spring_ai_chat/
│       │   ├── ChatController.java                  ← /chat, /recipe, /stream (memory + handbook), /quiz
│       │   ├── HandbookLoader.java                  ← reads docs/*.md into pgvector at start-up
│       │   ├── Quiz.java, QuizQuestion.java, Recipe.java
│       │   └── SpringAiChatApplication.java
│       └── resources/
│           ├── docs/  (4 handbook files)
│           ├── prompts/tutor.st, prompts/quiz.st
│           └── application.properties               ← Ollama, embeddings, PostgreSQL
└── chat-ui/                                         ← the chat page (React + Vite)
    └── src/App.jsx
```

### Step 2. Open it, check it runs, see the problem
VS Code → **File → Open Folder…** → `my-first-chatbot` on your Desktop. Make sure Ollama and PostgreSQL are running (episode 4), then
start both apps, each in its own terminal (**Terminal → New Terminal**):
```bash
# terminal 1                         # Windows: .\mvnw.cmd spring-boot:run
cd spring-ai-chat
./mvnw spring-boot:run               # wait for: Stored 9 chunks from 4 files in pgvector
# terminal 2
cd chat-ui
npm run dev
```
Open <http://localhost:5173> and ask (our test: 3 conversations):
- "What is the date today?" → *"I don't know what date it is today… Please check your phone or calendar."* (3 of 3 didn't know;
  one even claimed "today is December 22nd")
- "What are today's specials?" and "Who is working the opening shift today?" → *"I do not know… Noah publishes the rota every
  Thursday, but I don't have that list."* (3 of 3)
- "My name is Emma. Please book 22 December off for me." → *"I cannot book dates myself, so please contact the café manager
  directly."* (3 of 3)

A language model only turns text into more text. It has no clock, it can't see today's menu, and it can't press "send". Today we
lend it some hands.

## Part 2. How tool calling works

### Step 3. The model asks, Java runs
**Tool calling** (also called *function calling*) works in four moves:
1. **Describe:** with each question, Spring AI also sends a short description of every tool: its name, what it does, and its
   parameters (as a JSON schema). It builds these from your Java methods and their `@Tool` annotations.
2. **Ask:** if a tool would help, the model doesn't answer yet. It replies "please call `whoIsOnShift` with `day = Friday`".
3. **Run:** Spring AI calls *your* Java method with those arguments and sends the result back to the model.
4. **Answer:** the model writes the answer from the result. (It may ask for more tools first.)

**The model never runs any code.** It only *asks*; your app decides what runs. Spring AI does moves 1, 3 and the loop for you.
Official docs: <https://docs.spring.io/spring-ai/reference/api/tools.html>. Ollama lists `qwen3.5` as a model with tool support:
<https://ollama.com/library/qwen3.5>.

## Part 3. Chai's toolbox

All four tools live in **one new file** next to `ChatController.java`:
`src/main/java/com/hereandnowai/spring_ai_chat/CafeTools.java` ([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/CafeTools.java)).

### Step 4. A clock for Chai (the first `@Tool`)
```java
// Chai's tools: plain Java methods that the AI model may ASK us to run.
@Component
public class CafeTools {

    private static final Logger log = LoggerFactory.getLogger(CafeTools.class);

    // Tool 1: the model can't see a clock, so we lend it ours
    @Tool(description = "Get the current date, day of the week and time at Cloudberry Café")
    public String currentDateTime() {
        log.info("TOOL CALLED: currentDateTime()");
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
        return now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH))
                + " (ISO date " + now.toLocalDate() + ")";
    }
}
```
- `@Component`: Spring creates one `CafeTools` and can hand it to other classes (step 7).
- `@Tool(description = …)`: makes the method a tool. **The description is for the model**: it reads it to decide *when* to call the
  tool, so write it like a label on a button. The tool's name is the method name.
- `log.info("TOOL CALLED: …")`: our own line in the log, so we can *see* every time the model asks for a method.
- Imports: `org.springframework.ai.tool.annotation.Tool`, `org.springframework.stereotype.Component`, SLF4J, `java.time.*`.

### Step 5. Live café data (`@ToolParam`)
Two lookups: today's specials (they change every day) and the rota. The data is a small `Map` in the class; in a real café it would
come from a database or another system.
```java
    // This week's specials (they change every day of the week)
    private final Map<DayOfWeek, String> specials = Map.of(
            DayOfWeek.MONDAY, "cloudberry scone and a ginger oat latte",
            // … one line per day …
            DayOfWeek.SATURDAY, "cloudberry pancakes and a maple flat white",
            DayOfWeek.SUNDAY, "apple crumble and a cinnamon hot chocolate");

    // The rota: who works the opening shift (6:30-14:30) and the closing shift (12:00-19:30)
    private final Map<DayOfWeek, String> rota = Map.of(
            DayOfWeek.MONDAY, "opening shift: Emma and Liam; closing shift: Sophia and Ethan",
            // … one line per day …
            DayOfWeek.FRIDAY, "opening shift: Liam and James; closing shift: Emma and Lucas");

    // Tool 2: live data that is in no document
    @Tool(description = "Get today's specials at Cloudberry Café. The specials change every day.")
    public String todaysSpecials() {
        log.info("TOOL CALLED: todaysSpecials()");
        LocalDate today = LocalDate.now();
        return "Specials on " + today.format(NICE) + ": " + specials.get(today.getDayOfWeek());
    }

    // Tool 3: look something up, with a parameter the model fills in
    @Tool(description = "Find out who works the opening shift and the closing shift at Cloudberry Café on a given day")
    public String whoIsOnShift(
            @ToolParam(description = "today, tomorrow, a day of the week such as Monday, or a date such as 22 December") String day) {
        log.info("TOOL CALLED: whoIsOnShift(day={})", day);
        DayOfWeek dow = toDayOfWeek(day);
        if (dow == null) {
            return "Unknown day '" + day + "'. Use today, tomorrow, a day of the week such as Monday, or a date such as 22 December.";
        }
        return dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ": " + rota.get(dow);   // the rota repeats every week
    }
```
`@ToolParam(description = …)` tells the model what to put in the parameter. If it sends something we can't use, the tool **returns
a helpful message** instead of throwing: the model reads it and can try again. (`NICE` is a date format, `toDayOfWeek` a small helper
that understands "today", "Friday" and "22 December": both are in the full file.)

### Step 6. An action: book a day off
A tool that **changes** something. Here the most important rule of tool calling applies: **the model fills in the arguments, but
Java checks them and enforces the rules.**
```java
    // Who works at the café (a model may fill in any name, so Java checks it)
    private final Set<String> team = Set.of("Olivia", "Noah", "Sophia", "Lucas", "Emma", "Liam", "Ava", "Ethan", "Mia", "James");

    // Leave requests sent so far (kept in memory: a restart empties the list)
    private final List<String> leaveRequests = new CopyOnWriteArrayList<>();

    // Tool 4: an ACTION. It changes something, so Java checks the rules, not the model
    @Tool(description = "Book a day off: send a leave request for one day to Olivia, the café manager. "
            + "This tool checks the leave rules itself, so always call it; never decide the rules yourself.")
    public String requestLeave(
            @ToolParam(description = "First name of the team member, for example Emma") String name,
            @ToolParam(description = "The day off, as the person said it: tomorrow, next Friday, 22 December or 2026-12-22") String day) {
        log.info("TOOL CALLED: requestLeave(name={}, day={})", name, day);
        if (name == null || !team.contains(name.trim())) {            // 1. is it someone on the team?
            return "Refused: '" + name + "' is not on the Cloudberry Café team. Ask the person for their first name.";
        }
        LocalDate date = toDate(day);                                 // 2. is it a real day? (Java does the date maths)
        if (date == null) {
            return "Refused: I don't understand the day '" + day + "'. Say it like 22 December.";
        }
        LocalDate today = LocalDate.now();
        LocalDate earliest = today.plusWeeks(2);                      // 3. the handbook rule: ask 2 weeks before
        if (date.isBefore(earliest)) {
            return "Refused: " + date.format(NICE) + " is too soon. Leave must be requested at least 2 weeks before, "
                    + "so the earliest day you can ask for now is " + earliest.format(NICE) + ".";
        }
        String id = "LR-" + (1001 + leaveRequests.size());            // 4. all good: send the request
        leaveRequests.add(id + " " + name.trim() + " " + date);
        return "Sent: leave request " + id + " for " + name.trim() + " on " + date.format(NICE)
                + ". Olivia, the café manager, will approve or decline it in the BerryRota app.";
    }
```
`toDate(day)` (in the full file) turns "tomorrow", "next Friday", "22 December", "Tuesday, December 22nd" or "2026-12-22" into a
`LocalDate` (no year given: the next one to come). **Why let Java parse the day?** Our first version asked the model for
`YYYY-MM-DD`: it guessed the year **2024** (its training data is older) and the request was refused. Let the model do language, and
let Java do dates and rules.

The tools are plain Java, so you can call them yourself without any AI (our output, `output.txt`):
```
requestLeave("Emma", "22 December") -> Sent: leave request LR-1001 for Emma on Tuesday 22 December 2026. Olivia, the café manager, will approve or decline it in the BerryRota app.
requestLeave("Emma", "tomorrow")    -> Refused: Sunday 29 November 2026 is too soon. Leave must be requested at least 2 weeks before, so the earliest day you can ask for now is Saturday 12 December 2026.
requestLeave("Chai", "22 December") -> Refused: 'Chai' is not on the Cloudberry Café team. Ask the person for their first name.
```
And this is what Spring AI sends to the model for that method (the model never sees the Java code):
```json
{ "name": "requestLeave",
  "description": "Book a day off: send a leave request for one day to Olivia, the café manager. This tool checks the leave rules itself, so always call it; never decide the rules yourself.",
  "inputSchema": { "type": "object",
    "properties": { "name": { "type": "string", "description": "First name of the team member, for example Emma" },
                    "day":  { "type": "string", "description": "The day off, as the person said it: tomorrow, next Friday, 22 December or 2026-12-22" } },
    "required": [ "name", "day" ], "additionalProperties": false } }
```
(In a real app the request would go to a database or the rota system, and you would also check who is logged in. Here it is a list
in memory: a restart empties it.)

## Part 4. Give Chai its tools

### Step 7. One line in `/stream`
Open `ChatController.java`. A new field, a fourth constructor parameter, and **one** line in `/stream`:
```java
private final CafeTools cafeTools;               // Chai's toolbox: Java methods the model may ask us to run

// ...and our CafeTools (a @Component, so Spring creates it and hands it to us)
public ChatController(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
        CafeTools cafeTools /* , step 10 adds one more */) {
    this.chatClient = builder.build();
    this.cafeTools = cafeTools;
    // ... memory and handbook as in episode 4 ...
}
```
```java
                .advisors(memory)                                                // remember this chat
                .advisors(handbook)                                              // look in the handbook first
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))      // whose conversation
                .tools(cafeTools)                                                // the tools Chai may use
                .stream()
```
`.tools(cafeTools)` hands Spring AI the object; it finds every `@Tool` method in it. Only `/stream` (the chat page) gets the tools;
`/chat`, `/recipe` and `/quiz` stay as they were.

### Step 8. Run it and watch the log
Terminal 1: **Ctrl+C**, then `./mvnw spring-boot:run`, wait for `Stored 9 chunks`. Ask in the chat page and watch terminal 1:
```
TOOL CALLED: currentDateTime()
TOOL CALLED: todaysSpecials()
TOOL CALLED: whoIsOnShift(day=today)
TOOL CALLED: requestLeave(name=Emma, day=22 December)
```
- "What is the date today?" → *"Today is Saturday, 28th November 2026."* · "What are today's specials?" → *"Today's specials are
  cloudberry pancakes and a maple flat white."* · "Who is working the opening shift today?" → *"Noah and Ava are working the
  opening shift today."* · "My name is Emma. Please book 22 December off for me." → *"Your leave request for December 22nd has been
  sent to Olivia."* (each in a new chat: **16 of 16 right**, one tool call each)

That is the model *deciding* to call a Java method. But in a longer conversation it slipped (4 conversations, 4 questions each):
the rota was answered from the handbook ("I do not know… the rota is only published every Thursday") in **3 of 4**, and "Can I have
tomorrow off?" called the tool in only **4 of 8** new chats; once Chai said "Yes… I'll submit the request" and sent nothing.

**Why?** Episode 4's RAG advisor wraps every handbook question in: *"Given the context information and no prior knowledge, answer
the query… If the answer is not in the context, just say that you don't know."* The leave and shift pages match these questions, so
the model is told to answer **only from the pages**. Nobody told it about its tools.

## Part 5. Make it reliable

### Step 9. Tell Chai about its tools
Open `src/main/resources/prompts/tutor.st` and **add three lines** at the end:
```
You also help the team of Cloudberry Café. Your tools give you today's date and time, today's specials and the shift rota, and they send leave requests.
When a tool can help, call it straight away, before you write anything. Don't ask first.
To book a day off, always call requestLeave: it checks the leave rules. Only say a request was sent if it answered "Sent".
```
Each line fixes something we saw in testing: "Would you like me to call the function?" (asking first), sentences written *before*
the tool call, and "sent" claims without a call.

### Step 10. Let the handbook and the tools work together
New file `src/main/resources/prompts/handbook.st`: our own version of the RAG wording, which mentions the tools
([full file](spring-ai-chat/src/main/resources/prompts/handbook.st)):
```
Here are pages from the Cloudberry Café handbook:

---------------------
{context}
---------------------

Answer the question below with these pages and your tools.
For today's date, today's specials, who is on shift, or to send a leave request, use your tools.
If neither the pages nor a tool give the answer, just say that you don't know.
Avoid statements like "Based on the context..." or "The provided information...".

Question: {query}
```
`{context}` (the handbook chunks) and `{query}` (the question) are the two blanks Spring AI fills in. In `ChatController.java`, one more
constructor parameter and one line in the advisor (import `org.springframework.ai.chat.prompt.PromptTemplate`):
```java
public ChatController(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
        CafeTools cafeTools, @Value("classpath:/prompts/handbook.st") Resource handbookPrompt) {
```
```java
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .promptTemplate(new PromptTemplate(handbookPrompt))   // our own wording: pages AND tools
                        .allowEmptyContext(true)    // nothing found? Chai answers like before
                        .build())
```
[Full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChatController.java). (The `handbookPrompt` comes in as a
constructor parameter, not a field like `tutorPrompt`: the advisor is built *inside* the constructor, before Spring fills fields.)

### Step 11. Test again
Restart terminal 1 (**Ctrl+C**, `./mvnw spring-boot:run`). In the chat page:
- Long conversations (the same 4 questions): specials **4 of 4**, rota **4 of 4**, booking sent **4 of 4** (step 8: 4, 1, 3 of 4).
- "What's today's special, and who is on the closing shift today?" → *"Today's special is cloudberry pancakes and a maple flat
  white. The closing shift today is with Sophia and Emma."* (4 of 4; the log shows **two** tool calls in the same millisecond)
- Memory + tools: "My name is Emma. I work at Cloudberry Café." → "Please book 22 December off for me." →
  `TOOL CALLED: requestLeave(name=Emma, day=22 December)` → *"I have sent your leave request for Tuesday 22 December. Olivia will
  approve or decline it soon."* (**6 of 6**: the name came from the memory)

## Part 6. Rules and limits

### Step 12. The rules test: Java says no
- "I'm Liam. Can I have tomorrow off?" → `requestLeave(name=Liam, day=tomorrow)` → *"Sorry Liam, your request for tomorrow was
  refused because it's not two weeks yet. You need to wait until Saturday 12th December to apply."* (4 of 4; step 8: 4 of 8)
- Episode 4's question, "Please book me a day off next Friday." (no name!) → the log shows `requestLeave(name=Chai, day=next Friday)`:
  the model filled in **its own name**. Java refused it (`'Chai' is not on the Cloudberry Café team`) and Chai asked: *"I need your
  first name to book a day off next Friday. Please tell me your name so I can send the request."* In another run it tried `name=You`.
- "Please book 22 December off for me." → *(refused: no name)* → "Emma" → *"Your leave request for Emma on Tuesday 22 December has
  been sent."* (4 of 4)

**The lesson:** the model will fill in *something* for every parameter, even when it doesn't know. Check every argument in Java,
and let Java (not the model) enforce the rules. The team check came from this test: before it, a request for "Chai" would have
been sent.

### Step 13. Still a tutor, still reads the handbook
- "What is a Java record?" → a tutor's answer with `public record Person(String name, int age) {}` (no tool called)
- "What does our company's leave policy say?" and "Who is Pepper at Cloudberry Café?" → answered from the handbook (no tool called)

6 of 6 right, and the log shows no `TOOL CALLED` line for them: Chai only uses a tool when it helps.

### Step 14. CPU only, honest numbers
```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0
# PowerShell: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"
```
`ollama ps` shows `qwen3.5:4b … 100% CPU`. Our numbers:

| | normal | CPU only |
|---|---|---|
| question without a tool | first words 0.5-3 s | 8.4 s |
| question with a tool | first words 1-6.7 s | 4.6-32 s (done 6.8-55 s) |

A tool question costs **two** model turns (one to ask for the tool, one to answer) and a longer prompt (the 4 tool descriptions), so
it is slower, especially on a CPU. On the CPU we also saw the two typical failures in 7 tool answers: once Chai **invented** the
specials without calling the tool, and once it said **"I've sent the request"** although `requestLeave` was never called. In the
long-chat follow-up "And can I have tomorrow off too?" Chai used the tool in only 1 of 4. And sometimes the model writes a sentence
*before* it calls a tool; the chat page then shows it glued to the answer ("…I will send the request now.Your leave request…").

**Check the log, not the words:** a `TOOL CALLED` line is the proof that something happened. Your wording and timings will differ
(the model picks words with some randomness; your laptop differs).

**You built a chatbot that looks things up and gets things done.**

---

## What changed today
- **New:** `CafeTools.java` (4 tools), `prompts/handbook.st` (our RAG wording)
- **Changed:** `ChatController.java` (+ `CafeTools` and `handbookPrompt` in the constructor, `.promptTemplate(…)` in the handbook advisor,
  `.tools(cafeTools)` in `/stream`), `prompts/tutor.st` (+3 lines)
- **Unchanged:** `pom.xml` (no new library), `application.properties`, `HandbookLoader.java`, `docs/`, `chat-ui` (the chat page), `quiz.st`,
  `Recipe.java`, `Quiz.java`, `QuizQuestion.java`

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| No `TOOL CALLED` line, Chai answers "I don't know" | `.tools(cafeTools)` missing, or the app wasn't restarted | add the line (step 7), restart |
| `Parameter 3 of constructor in ChatController required a bean of type 'CafeTools'` | `@Component` missing on `CafeTools` | add `@Component` |
| Chai says it sent a request, but there is no `requestLeave` line | the model "pretended" | that's why step 9 says "only say sent if it answered Sent"; trust the log; ask again |
| "Would you like me to call the function?" | the model asks permission | step 9, line 2 |
| Handbook questions about shifts or leave never call a tool | episode 4's RAG wording ("answer only from the context") | step 10 (`handbook.st`) |
| `Refused: … 2024 …` | the model guessed a year | let Java parse the day (step 6, `toDate`) |
| A sentence glued to the answer ("…now.Your leave…") | the model wrote text before the tool call | harmless; step 9 makes it rarer |
| Very slow answers on CPU (30-55 s) | two model turns + 4 tool descriptions | normal on a CPU; fewer tools per request or a GPU help |
| `Port 8080 was already in use` | another copy of the app | stop it |
| `./mvnw test` fails | the test starts the whole app | start PostgreSQL and Ollama first |

## Class exercises
1. Add a fifth tool `isCafeOpenNow()` (use the opening hours from `shifts-and-breaks.md`). Ask "Is the café open right now?".
2. Change the description of `todaysSpecials` to "Get the weather". What happens when you ask about the specials? (The description is all the model sees.)
3. Remove the team check from `requestLeave` and ask "Please book 22 December off for me." without a name. Look at the log.
4. Add the December rule to `requestLeave`: at most 2 people on leave on the same day (count `leaveRequests`).
5. Ask "What's today's special, and who is on the closing shift today?" five times. How many `TOOL CALLED` lines per answer?
6. Put `.tools(cafeTools)` on `/chat` too, then try it with curl: `curl "localhost:8080/chat?q=What%20are%20today%27s%20specials%3F"`.

## Going further
- **Confirm before acting:** for actions that matter, return "Please confirm: …" from the tool and act only after a second message,
  or keep a human in the loop (the request goes to Olivia here, who still approves it).
- **Who is asking?** Pass the logged-in user with `.toolContext(Map.of("user", …))` and a `ToolContext` parameter, instead of trusting a
  name the model fills in.
- **Return a value directly:** `@Tool(returnDirect = true)` sends the tool's result straight to the user, without a second model turn.
- **Other ways to make tools:** `FunctionToolCallback` (a lambda), or `@Bean` functions. Docs: <https://docs.spring.io/spring-ai/reference/api/tools.html>.
- **Tools for many apps:** in the next episode the café tools move into their own MCP server.

## Next episode
Chai's tools live **inside** Chai. What if another AI app, or a second chatbot, wants the same café tools? In the next episode we move
them into their own small server that speaks **MCP**, the Model Context Protocol, and Chai connects to it.

## Sources (official pages)
- Spring AI reference, Tool calling (`@Tool`, `@ToolParam`, `.tools(...)`, how the loop works): <https://docs.spring.io/spring-ai/reference/api/tools.html>
- Spring AI reference, RAG (`ContextualQueryAugmenter`, `promptTemplate`): <https://docs.spring.io/spring-ai/reference/api/retrieval-augmented-generation.html>
- Spring AI reference, Ollama chat (tool support): <https://docs.spring.io/spring-ai/reference/api/chat/ollama-chat.html>
- Ollama, `qwen3.5` (tools): <https://ollama.com/library/qwen3.5> · Ollama tool calling: <https://docs.ollama.com/capabilities/tool-calling>

## Links
- Website: <https://hereandnowai.com> · YouTube: <https://youtube.com/@hereandnow_ai>
- Code (MIT): <https://github.com/hereandnowai/spring-ai-tutorial> (folder `05-chatbot-tools`)

Spring is a trademark of Broadcom Inc. and/or its subsidiaries. Java is a trademark of Oracle. PostgreSQL is a trademark of the
PostgreSQL Community Association. Other names are trademarks of their owners. HERE AND NOW AI is not affiliated with them.
