# Spring AI Tutorial, Episode 4 of 10: Your Java AI Chatbot Answers From Your Documents (RAG + pgvector)

**HERE AND NOW AI** · *AI is Good* · class handout

Episode 4 of 10 of **Spring AI for Java Developers** on the [HERE AND NOW AI YouTube channel](https://youtube.com/@hereandnow_ai).
This episode **continues the chatbot from episodes 1 to 3** (same `my-first-chatbot` folder, same two apps). At the end of
episode 3 we asked Chai "What does our company's leave policy say?", and it didn't know: it has never seen your documents.
Today Chai **reads a handbook and answers from it**, in the same chat page, and keeps its memory. This is called **RAG**
(Retrieval-Augmented Generation). The handbook is stored as vectors in **PostgreSQL** with the **pgvector** extension, and
everything still runs **on your own laptop**: no API key, no bill, no graphics card needed.

```
          once, at start-up                                          every question in the chat page
 docs/*.md ─► read ─► split into chunks ─► embed ─► PostgreSQL     "What does our leave policy say?" ─► embed ─► the closest chunks
                                       (768 numbers per chunk)     + pgvector                                     (score ≥ 0.5, max 4)
                                                                                                                       │
                    Chai (qwen3.5:4b) answers from those chunks  ◄──  question + chunks + the chat memory  ◄───────────┘
```

The handbook belongs to **Cloudberry Café, a made-up coffee shop** (each file says so): Olivia is the manager, Noah the shift
lead, Sophia the head barista, Lucas looks after lost and found, and Pepper is the café's cat.

**Starting fresh?** Copy the episode 3 folder [`03-chatbot-memory`](../03-chatbot-memory) from this repo to your Desktop,
rename it `my-first-chatbot`, run `npm install` once inside `chat-ui`, and you're exactly where episode 4 starts.

**6 parts, 14 steps.** Tick each one as you go.

| Part | Step | |
|---|---|---|
| 1. Where we left off | 1. Recap episodes 1-3 · 2. Open it, check it runs, see the problem | ☐ ☐ |
| 2. How RAG works | 3. An open-book exam · 4. Meaning as numbers | ☐ ☐ |
| 3. A database for vectors | 5. Install PostgreSQL 18 · 6. Add pgvector · 7. Create Chai's database | ☐ ☐ ☐ |
| 4. Connect Chai to the database | 8. Swap the libraries in pom.xml · 9. Configure the models and the database | ☐ ☐ |
| 5. Feed Chai the handbook | 10. Add the handbook files · 11. Write the loader, run it, look inside | ☐ ☐ |
| 6. Answer from the documents | 12. Add the RAG advisor · 13. Ask Chai about the handbook · 14. The honesty test | ☐ ☐ ☐ |

Commands are shown for **macOS** first, then **Windows** (and Linux where it differs). More Windows commands, the Explorer
tree and the reasons behind our choices: [NOTES.md](NOTES.md). Every result below comes from real runs: [`output.txt`](output.txt).

**What you need** (official download links):
- From episode 1: Java 21 (Eclipse Temurin) <https://adoptium.net/temurin/releases/?version=21> · Ollama <https://ollama.com/download>
  with `qwen3.5:4b` · VS Code <https://code.visualstudio.com/download> + "Extension Pack for Java" · Node.js (LTS) <https://nodejs.org/en/download>
- **New today:** the embedding model `nomic-embed-text` <https://ollama.com/library/nomic-embed-text> · PostgreSQL 18
  <https://www.postgresql.org/download/> · pgvector <https://github.com/pgvector/pgvector> · Mac: Homebrew <https://brew.sh> ·
  Windows (option): Docker Desktop <https://docs.docker.com/desktop/>

> **Tested for real** (Mac, Apple silicon), normally and with the chat model **forced onto the CPU only**: Java 21, Spring Boot
> 4.2.0, Spring AI 2.1.0-M1, Ollama 0.32.13, `qwen3.5:4b`, `nomic-embed-text`, PostgreSQL 18.7 + pgvector 0.8.2 (Homebrew) on
> port 5433, Node.js 26, Vite 8. The Windows, Linux and Docker commands come from the official pages linked next to them; we did
> not run them on those systems.

---

## Part 1. Where we left off

### Step 1. Recap episodes 1-3
- **Episode 1:** a laptop ready for AI, a Spring Boot project, `/chat`, `/recipe` (answers as Java objects), `/stream` (answers
  that stream in) and a React chat page.
- **Episode 2:** Chai's job description (a system prompt in `prompts/tutor.st` with a `{level}` blank), the "Explain for"
  dropdown, and a quiz with clickable quiz cards.
- **Episode 3:** a chat memory (`MessageChatMemoryAdvisor`), one memory per person (a chat id), a **New chat** button, and a
  small H2 database file so the memory survives a restart.

```
my-first-chatbot/
├── spring-ai-chat/                                  ← the Java app (Spring Boot + Spring AI)
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/hereandnowai/spring_ai_chat/
│       │   ├── ChatController.java                  ← /chat, /recipe, /stream (memory), /quiz
│       │   ├── Quiz.java, QuizQuestion.java, Recipe.java
│       │   └── SpringAiChatApplication.java
│       └── resources/
│           ├── prompts/tutor.st, prompts/quiz.st
│           └── application.properties               ← Ollama + the H2 memory file
└── chat-ui/                                         ← the chat page (React + Vite)
    └── src/App.jsx
```

### Step 2. Open it, check it runs, see the problem
VS Code → **File → Open Folder…** → `my-first-chatbot` on your Desktop. Check Ollama (`ollama list` shows `qwen3.5:4b`), then
start both apps, each in its own terminal (**Terminal → New Terminal**):
```bash
# terminal 1                         # Windows: .\mvnw.cmd spring-boot:run
cd spring-ai-chat
./mvnw spring-boot:run
# terminal 2
cd chat-ui
npm run dev
```
Open <http://localhost:5173> and ask:
- "What does our company's leave policy say?" → *"I don't know your specific company rules because I only know how to teach you
  Java…"* (didn't know, 4 of 4 in our test)
- "Who is Pepper at Cloudberry Café?" → *"Pepper is a friendly character from the game Harry Potter…"* (invented, 4 of 4: also a
  robot barista, a book character, a learning guide)

Worse than "I don't know": when a model doesn't know, it often **makes something up** that sounds right.

## Part 2. How RAG works

### Step 3. An open-book exam
A language model learned from public text. It has never seen your handbook, and we don't retrain it. Instead, we let it take an
**open-book exam**: before each question, our app finds the right pages and puts them on the desk.
1. **Retrieval:** find the few passages of your documents that match the question.
2. **Augmentation:** add those passages to the prompt, next to the question.
3. **Generation:** the model writes the answer from those passages.

Our app does it in **two moves**:
- **Once, at start-up (load):** read each handbook file → cut it into small **chunks** → turn every chunk into a **vector** →
  store it in PostgreSQL.
- **Every question (ask):** turn the question into a vector → find the closest chunks → send them to the model with the question.

Official docs: <https://docs.spring.io/spring-ai/reference/api/retrieval-augmented-generation.html>. (The name comes from a
2020 research paper by Lewis et al., <https://arxiv.org/abs/2005.11401>.)

### Step 4. Meaning as numbers
Download the **embedding model** (about 274 MB; same command on every system):
```bash
ollama pull nomic-embed-text
```
An embedding model reads a piece of text and turns it into a list of numbers, a **vector**. `nomic-embed-text` always gives
**768 numbers**. Think of the vector as a spot on a giant *map of meaning*: texts that mean similar things land close together.
"How much time off do I get?" and "Every full-time team member gets 25 days of paid annual leave" share almost no words, but they
are neighbours on the map (score 0.635 in our test). That is how RAG finds the right page.

Optional check (Ollama must be running; on Windows PowerShell the quoting differs, so you may skip it):
```bash
curl -s localhost:11434/api/embed -d '{"model":"nomic-embed-text","input":"How much time off do I get?"}' | head -c 120
```
Rule: the **same** embedding model must embed the documents *and* the questions, or the positions can't be compared.

## Part 3. A database for vectors

**PostgreSQL** is a popular free, open-source database. **pgvector** is a free, open-source extension that adds a `vector`
column type and fast "find the nearest vectors" search to it. Our vectors live in an ordinary table, and from today Chai's chat
memory lives in the same database.

We run PostgreSQL on **port 5433** (the default is 5432), so it never clashes with another PostgreSQL you may already have. If
this is your only PostgreSQL you may keep 5432: then write 5432 everywhere this handout says 5433.

> **Pick one path and stay on it:**
> * **macOS:** Homebrew (steps 5 to 7 below, what we tested).
> * **Windows:** *either* Docker Desktop (simplest: steps 5 + 6 in one command) *or* the official installer + building pgvector.
> * **Linux (Ubuntu/Debian):** the PostgreSQL APT repository (two packages).

### Step 5. Install PostgreSQL 18
Official download page for every system: <https://www.postgresql.org/download/>. We use version **18**: the Homebrew pgvector
package is built for it, and the official Windows installer offers it.

**macOS (Homebrew).** Homebrew: <https://brew.sh> · formula page: <https://formulae.brew.sh/formula/postgresql@18>
```bash
brew install postgresql@18
echo "port = 5433" >> /opt/homebrew/var/postgresql@18/postgresql.conf   # Intel Macs: /usr/local/var/postgresql@18/...
brew services run postgresql@18        # start it now ("start" instead of "run" also starts it at every login)
```
`postgresql@18` is *keg-only*: its tools are not on your PATH, so we call them with the full path
`/opt/homebrew/opt/postgresql@18/bin/psql` (Intel Macs: `/usr/local/opt/postgresql@18/bin/psql`).

**Windows (official installer, by EDB).** <https://www.postgresql.org/download/windows/> → **Download the installer** →
PostgreSQL **18.x**, *Windows x86-64*. In the wizard:
1. Installation directory: keep `C:\Program Files\PostgreSQL\18`.
2. Components: keep all four ticked (**PostgreSQL Server**, pgAdmin 4, Stack Builder, **Command Line Tools**).
3. Data directory: keep the default.
4. **Password:** choose a password for the administrator user **`postgres`**, and write it down.
5. **Port:** type **5433**.
6. Locale: keep the default. Finish (you can skip Stack Builder at the end).

PostgreSQL now runs as a Windows service. Its command-line tool is `"C:\Program Files\PostgreSQL\18\bin\psql.exe"`.
*Using Docker instead? Skip this step: step 6, option W2 gives you PostgreSQL 18 and pgvector together.*

**Linux (Ubuntu/Debian).** From <https://www.postgresql.org/download/linux/ubuntu/>:
```bash
sudo apt install -y postgresql-common
sudo /usr/share/postgresql-common/pgdg/apt.postgresql.org.sh
sudo apt update
sudo apt install postgresql-18
sudo sed -i 's/^port = .*/port = 5433/' /etc/postgresql/18/main/postgresql.conf && sudo systemctl restart postgresql
```

### Step 6. Add pgvector
Official page: <https://github.com/pgvector/pgvector> (installation for every system).

> **The gotcha:** pgvector must be built **for your exact PostgreSQL major version**. The Homebrew `pgvector` package is only built
> for the newest versions (18 and 19). An older PostgreSQL (for example 14) on the same Mac can't load it:
> `extension "vector" is not available`. With PostgreSQL 18 it loads on the first try.

**macOS:**
```bash
brew install pgvector
ls /opt/homebrew/lib/postgresql@18/vector.dylib       # must exist: pgvector is built for PostgreSQL 18
brew services restart postgresql@18                   # only if PostgreSQL was already running before this step
```

**Windows, option W1: build it** (the official pgvector instructions). Install **Visual Studio** (the free Community edition, or
"Build Tools for Visual Studio") with the workload **"Desktop development with C++"**, and [Git for Windows](https://git-scm.com/download/win).
Then open **"x64 Native Tools Command Prompt for VS"** *as administrator* and run:
```bat
set "PGROOT=C:\Program Files\PostgreSQL\18"
cd %TEMP%
git clone --branch v0.8.2 https://github.com/pgvector/pgvector.git
cd pgvector
nmake /F Makefile.win
nmake /F Makefile.win install
```
(The pgvector README shows the newest version tag and `PostgreSQL\19`; any recent `v0.8.x` tag works; use **18** if you installed 18.)

**Windows (or any OS), option W2: Docker Desktop** (simplest; PostgreSQL 18 with pgvector already inside). Install Docker Desktop:
<https://docs.docker.com/desktop/setup/install/windows-install/> (Mac/Linux: <https://docs.docker.com/desktop/>; note Docker's terms
on that page: commercial use in larger enterprises needs a paid subscription). Start Docker Desktop, then in a terminal:
```bash
docker run -d --name chai-db -p 5433:5432 -e POSTGRES_USER=chai -e POSTGRES_PASSWORD=chai -e POSTGRES_DB=chai pgvector/pgvector:pg18
```
This one command creates the user `chai` (password `chai`, an administrator inside the container) and the database `chai` on
port 5433, so in step 7 you only need the `CREATE EXTENSION` command. Stop it later with `docker stop chai-db`, start it again with
`docker start chai-db`.

**Linux (Ubuntu/Debian):**
```bash
sudo apt install postgresql-18-pgvector
```

### Step 7. Create Chai's database
A user `chai` (password `chai`; fine for learning, never for real data), a database `chai` that it owns, and pgvector switched
on in that database. Turning on pgvector (`CREATE EXTENSION`) needs the **administrator**, once per database.

**macOS** (your Mac user is the administrator of a Homebrew PostgreSQL):
```bash
PSQL=/opt/homebrew/opt/postgresql@18/bin/psql
$PSQL -p 5433 -d postgres -c "CREATE ROLE chai LOGIN PASSWORD 'chai';"
$PSQL -p 5433 -d postgres -c "CREATE DATABASE chai OWNER chai;"
$PSQL -p 5433 -d chai     -c "CREATE EXTENSION IF NOT EXISTS vector;"
$PSQL -p 5433 -d chai     -c "SELECT extname, extversion FROM pg_extension;"
```
Our output:
```
CREATE ROLE
CREATE DATABASE
CREATE EXTENSION
 extname | extversion
---------+------------
 plpgsql | 1.0
 vector  | 0.8.2
(2 rows)
```
**Windows (installer, PowerShell):** the administrator is `postgres` with the password from step 5:
```powershell
$PSQL = "C:\Program Files\PostgreSQL\18\bin\psql.exe"
& $PSQL -U postgres -p 5433 -d postgres -c "CREATE ROLE chai LOGIN PASSWORD 'chai';"
& $PSQL -U postgres -p 5433 -d postgres -c "CREATE DATABASE chai OWNER chai;"
& $PSQL -U postgres -p 5433 -d chai     -c "CREATE EXTENSION IF NOT EXISTS vector;"
& $PSQL -U postgres -p 5433 -d chai     -c "SELECT extname, extversion FROM pg_extension;"
```
**Docker (any OS):** user and database already exist; only:
```bash
docker exec -it chai-db psql -U chai -d chai -c "CREATE EXTENSION IF NOT EXISTS vector;"
```
**Linux:** the administrator is the `postgres` system user: `sudo -u postgres psql -p 5433 -d postgres -c "..."` with the same commands.

You should see `vector` in the list (a newer `0.8.x` is fine). If you run `CREATE EXTENSION vector` as `chai` on a fresh
database, you get `ERROR: permission denied to create extension "vector"` · `HINT: Must be superuser to create this extension.`

## Part 4. Connect Chai to the database

### Step 8. Swap the libraries in pom.xml
Open `spring-ai-chat/pom.xml`. Inside `<dependencies>`: **add** two libraries and **remove** H2 (the memory moves into PostgreSQL).
No version numbers: the Spring AI BOM picks them (we got 2.1.0-M1).
```xml
<!-- add: the pgvector vector store (it also brings the PostgreSQL driver) -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-vector-store-pgvector</artifactId>
</dependency>
<!-- add: Spring AI's RAG building blocks (the advisor we use in step 12) -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-rag</artifactId>
</dependency>

<!-- remove: episode 3's small file database
<dependency>
    <groupId>com.h2database</groupId>
    <artifactId>h2</artifactId>
    <scope>runtime</scope>
</dependency>
-->
```
Keep `spring-ai-starter-model-chat-memory-repository-jdbc` from episode 3: it works with PostgreSQL too.
**Why one database?** Spring Boot sets up one database connection for you. Instead of two databases (H2 for the memory,
PostgreSQL for the vectors), Chai keeps everything in PostgreSQL. Old conversations in the H2 file don't move over; you may
delete `chai-memory.mv.db` (the two `.gitignore` lines can stay).

### Step 9. Configure the models and the database
Open `src/main/resources/application.properties`. Keep the Ollama lines from episode 1. **Replace** episode 3's two H2 lines
(`spring.datasource.url=jdbc:h2:file:./chai-memory` and its comment) with this block, so the end of the file reads:
```properties
# The embedding model: turns a piece of text into a list of 768 numbers
spring.ai.ollama.embedding.model=nomic-embed-text

# Chai's database: PostgreSQL with pgvector (port 5433, database chai). It holds the memory AND the handbook.
spring.datasource.url=jdbc:postgresql://localhost:5433/chai
spring.datasource.username=chai
spring.datasource.password=chai
# Create the memory table when the app starts (only if it isn't there yet)
spring.ai.chat.memory.repository.jdbc.initialize-schema=always

# Let Spring AI create the vector table: 768 numbers per piece of text
spring.ai.vectorstore.pgvector.initialize-schema=true
spring.ai.vectorstore.pgvector.dimensions=768
# For learning: an empty table at every start, so the handbook is read again (edit a file, restart, done)
spring.ai.vectorstore.pgvector.remove-existing-vector-store-table=true
```
| property | meaning |
|---|---|
| `embedding.model=nomic-embed-text` | **required**: without it Spring AI asks Ollama for its default embedding model (`mxbai-embed-large`), and the app doesn't start if you haven't pulled that one |
| `datasource.*` | where PostgreSQL runs (port 5433, database `chai`) and who we are (`chai`/`chai`) |
| `memory…initialize-schema=always` | same as episode 3: create Chai's memory table, now in PostgreSQL |
| `pgvector.initialize-schema=true` | Spring AI creates the vector table and its index. The default is **false** (you must opt in) |
| `dimensions=768` | must equal the embedding model's vector length |
| `remove-existing-vector-store-table=true` | **learning only**: drop and recreate the vector table at each start, so the handbook is never stored twice (the memory table is not touched) |

## Part 5. Feed Chai the handbook

### Step 10. Add the handbook files
In `src/main/resources`, create a folder **`docs`** and put the four Markdown files in it:
[`leave-policy.md`](spring-ai-chat/src/main/resources/docs/leave-policy.md),
[`shifts-and-breaks.md`](spring-ai-chat/src/main/resources/docs/shifts-and-breaks.md),
[`staff-perks.md`](spring-ai-chat/src/main/resources/docs/staff-perks.md),
[`cafe-faq.md`](spring-ai-chat/src/main/resources/docs/cafe-faq.md).
They describe **Cloudberry Café, a made-up coffee shop**. Later, swap in your own documents (plain text or Markdown).

### Step 11. Write the loader, run it, look inside
New file next to `ChatController.java`: `src/main/java/com/hereandnowai/spring_ai_chat/HandbookLoader.java`
([full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/HandbookLoader.java)):
```java
// Runs once, when the app starts: read the handbook, cut it into chunks, store them in pgvector
@Component
public class HandbookLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(HandbookLoader.class);
    private final VectorStore vectorStore;
    private final Resource[] files;

    public HandbookLoader(VectorStore vectorStore,
                          @Value("classpath:docs/*.md") Resource[] files) {
        this.vectorStore = vectorStore;
        this.files = files;
    }

    @Override
    public void run(ApplicationArguments args) {
        // chunks of about 100 tokens (a token is a piece of a word)
        var splitter = TokenTextSplitter.builder().withChunkSize(100).build();
        int total = 0;
        for (Resource file : files) {
            List<Document> whole = new TextReader(file).get();  // 1. read
            List<Document> chunks = splitter.apply(whole);       // 2. split
            vectorStore.add(chunks);                             // 3. embed + store
            log.info("{}: {} chunks", file.getFilename(), chunks.size());
            total += chunks.size();
        }
        log.info("Stored {} chunks from {} files in pgvector", total, files.length);
    }
}
```
(VS Code offers the imports: `org.springframework.ai.document.Document`, `org.springframework.ai.reader.TextReader`,
`org.springframework.ai.transformer.splitter.TokenTextSplitter`, `org.springframework.ai.vectorstore.VectorStore`, and the Spring
Boot / SLF4J ones; or copy them from the full file.)
**Why chunks?** A whole file mixes many topics, so its one vector is a blurry average, and the prompt should only contain the few
paragraphs that matter. `TokenTextSplitter` cuts by tokens (100 tokens ≈ 75 English words; the default is 800, too big for our
tiny files) and prefers to cut at the end of a sentence. `vectorStore.add(chunks)` asks the embedding model for each chunk's
768 numbers and inserts one row per chunk.

Make sure Ollama and PostgreSQL are running. Terminal 1: **Ctrl+C**, then `./mvnw spring-boot:run` (Windows: `.\mvnw.cmd spring-boot:run`;
the first run downloads the new libraries). Our log:
```
Initializing PGVectorStore schema for table: vector_store in schema: public
Started SpringAiChatApplication in 1.239 seconds (process running for 1.398)
cafe-faq.md: 2 chunks
leave-policy.md: 3 chunks
shifts-and-breaks.md: 2 chunks
staff-perks.md: 2 chunks
Stored 9 chunks from 4 files in pgvector
```
**Wait for the `Stored 9 chunks` line before you ask anything** (Spring Boot prints `Started` before the loader runs). On a Mac you
may also see one red `ERROR … MacOSDnsServerAddressStreamProvider` line: harmless (episode 1).

Look inside (terminal 3, app running):
```bash
PGPASSWORD=chai /opt/homebrew/opt/postgresql@18/bin/psql -h localhost -p 5433 -U chai -d chai
# Windows: $env:PGPASSWORD="chai"; & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5433 -U chai -d chai
# Docker:  docker exec -it chai-db psql -U chai -d chai
```
```sql
\dt                                                                -- vector_store + spring_ai_chat_memory
SELECT count(*) FROM vector_store;                                 -- 9: one row per chunk
SELECT metadata->>'source' AS file, vector_dims(embedding) AS dims,
       left(replace(content, E'\n', ' '), 46) AS starts_with
FROM vector_store ORDER BY 1, 3;                                   -- dims = 768 on every row
\d vector_store                                                    -- 4 columns + the HNSW index
\q
```
Our results (full output in `output.txt`): two tables, `spring_ai_chat_memory` and `vector_store`; **9** rows, each with
`dims = 768`; the columns `id` (uuid), `content` (the chunk text), `metadata` (json, e.g. the file name in `source`) and
`embedding vector(768)`, plus an HNSW index for fast cosine search.

## Part 6. Answer from the documents

### Step 12. Add the RAG advisor
Open `ChatController.java` (only this file changes; `tutor.st` and the chat page stay as they are). A new field, a third
constructor parameter, the advisor, and **one** line in `/stream`:
```java
private final RetrievalAugmentationAdvisor handbook;   // Chai's library: finds the right handbook pages

// ...and the VectorStore: our handbook chunks in PostgreSQL + pgvector
public ChatController(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore) {
    this.chatClient = builder.build();
    this.memory = MessageChatMemoryAdvisor.builder(chatMemory).build();
    this.handbook = RetrievalAugmentationAdvisor.builder()
            .documentRetriever(VectorStoreDocumentRetriever.builder()
                    .vectorStore(vectorStore)
                    .similarityThreshold(0.5)   // only chunks that are close enough in meaning
                    .topK(4)                    // at most the 4 closest chunks
                    .build())
            .queryAugmenter(ContextualQueryAugmenter.builder()
                    .allowEmptyContext(true)    // nothing found? Chai answers like before
                    .build())
            .build();
}
```
```java
                .advisors(memory)                                                // remember this chat
                .advisors(handbook)                                              // look in the handbook first
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))      // whose conversation
```
Imports: `org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor`,
`org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever`,
`org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter`, `org.springframework.ai.vectorstore.VectorStore`.
[Full file](spring-ai-chat/src/main/java/com/hereandnowai/spring_ai_chat/ChatController.java).

**What the advisor does with each question:** it embeds the question, asks pgvector for the closest chunks (at most 4, score 0.5
or more), and, if it found any, rewrites the question like this (Spring AI 2.1.0-M1's default text, `ContextualQueryAugmenter`):
```
Context information is below.

---------------------
{context}
---------------------

Given the context information and no prior knowledge, answer the query.

Follow these rules:

1. If the answer is not in the context, just say that you don't know.
2. Avoid statements like "Based on the context..." or "The provided information...".

Query: {query}

Answer:
```
If **no** chunk scores 0.5 or more, `allowEmptyContext(true)` sends the question unchanged, so Java questions still get a tutor's
answer. (Without it, Spring AI would tell the model to say it can't answer.) The memory advisor runs first and stores your plain
question, not the handbook text.
**Why 0.5?** In our test, the best chunk for each handbook question scored 0.55 to 0.82, for Java and other questions 0.38 to 0.45 (all scores in `output.txt`).
For other documents, measure and pick your own value.

Restart terminal 1 (**Ctrl+C**, `./mvnw spring-boot:run`) and wait for `Stored 9 chunks`. The chat page keeps running.

### Step 13. Ask Chai about the handbook
In the chat page:
- "What does our company's leave policy say?" → *"Your team gets 25 days of paid annual leave plus one day off for your birthday
  each year. You can carry over up to five unused leave days into the next year, but they must be used by March 31st. To ask for
  time off, you need to request it in the BerryRota app at least two weeks before."* (from the handbook 4 of 4; small mix-ups in 2,
  for example "Ask Olivia or Noah", but only Olivia approves leave)
- "Who is Pepper at Cloudberry Café?" → *"Pepper is a ginger cat who sleeps in the window seat. He is never allowed behind the
  counter or in the kitchen. Do not feed him from the menu."* (4 of 4)
- The memory still works: "My name is Emma. I work at Cloudberry Café." → "How many days of annual leave do I get?" → "What's my
  name?" → *"Your name is Emma, and you work at Cloudberry Café…"* (2 of 2). The memory now lives in PostgreSQL: it survived a restart
  in 4 of 5 tries.

Each answer started in under about a second on our test machine (the first question after a start: about 3 seconds, while
Ollama loads the model).

### Step 14. The honesty test
- "How many days of leave do interns get?" (the handbook only covers full-time and part-time team members) → *"Interns are not
  mentioned in the handbook, so I do not know how much leave they get."* (4 of 4 honest)
- "What is a Java record?" (no chunk reaches 0.5) → a normal tutor's answer with `public record Point(int x, int y) {}` (4 of 4)
- "Can I bring my dog to work?" (not in the handbook, but close enough to the perks and shifts pages to send them along) →
  honest in **2 of 4** (*"I don't know if dogs are allowed … the handbook doesn't mention pets"*); once *"Yes, you can …"* followed by
  "please confirm"; once it **invented** a rule (*"dogs are allowed in the café during opening hours"*).

**The lesson:** RAG makes a small model far more accurate, but it doesn't always follow the "say you don't know" rule. For answers
that matter, test them (episode 8 of this series) or use a bigger model.

CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` (PowerShell: put the whole
`"-Dspring-boot.run.arguments=..."` in quotes), then `ollama ps` shows `qwen3.5:4b … 100% CPU`. Same answers, first words after
about 8 to 13 seconds on our machine. Your wording and timings will differ (the model picks words with some randomness; your
laptop differs), but the **chunks and scores** should match ours: the same embedding model always gives the same vectors.

**You built a chatbot that answers from your own documents.**

---

## What changed today
- **Changed:** `ChatController.java` (the RAG advisor), `pom.xml` (+2 libraries, −H2), `application.properties` (embedding model,
  PostgreSQL, pgvector)
- **New:** `HandbookLoader.java`, the `docs/` folder with 4 handbook files
- **Unchanged:** `chat-ui/src/App.jsx` (the chat page), `prompts/tutor.st`, `prompts/quiz.st`, `Recipe.java`, `Quiz.java`, `QuizQuestion.java`
- **No longer used:** `chai-memory.mv.db` (episode 3's H2 file; the memory lives in PostgreSQL now)

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `Connection to localhost:5433 refused` | PostgreSQL not running, or on another port | Mac: `brew services run postgresql@18` (and check `port = 5433`); Windows: *Services* → `postgresql-x64-18` → Start; Docker: `docker start chai-db` |
| `ERROR: extension "vector" is not available` | pgvector is not installed **for this PostgreSQL version** | use PostgreSQL 18 (step 5) or the Docker image |
| `ERROR: permission denied to create extension "vector"` · `HINT: Must be superuser…` | `CREATE EXTENSION` run as `chai` | run it once as the administrator (Mac: your user; Windows: `-U postgres`) |
| `model "mxbai-embed-large" not found` | `spring.ai.ollama.embedding.model` missing | add `spring.ai.ollama.embedding.model=nomic-embed-text` |
| `model "nomic-embed-text" not found` | embedding model not pulled | `ollama pull nomic-embed-text` |
| `expected 1024 dimensions, not 768` | `dimensions` ≠ the embedding model's vector length | `dimensions=768`, restart |
| `password authentication failed for user "chai"` | wrong password, or the role wasn't created | redo step 7, command 1 |
| Handbook questions get "I don't know" or a made-up answer | asked before `Stored 9 chunks`, or no chunk reaches the threshold | wait for the line; lower the threshold a little (e.g. 0.45) and test again |
| Java questions get "I don't know" | `allowEmptyContext(true)` missing | add it to the `ContextualQueryAugmenter` (step 12) |
| `Port 8080 was already in use` | another copy of the app | stop it, or `-Dspring-boot.run.arguments=--server.port=8090` (then change the address in `App.jsx`) |
| `psql: command not found` (Mac) | `postgresql@18` is keg-only | use `/opt/homebrew/opt/postgresql@18/bin/psql` |
| `Cannot connect to the Docker daemon` | Docker Desktop not running | start Docker Desktop, then `docker start chai-db` |
| `./mvnw test` fails | the test starts the whole app | start PostgreSQL and Ollama first (`./mvnw spring-boot:run` doesn't run tests) |

## Class exercises
1. Add a fifth handbook file (e.g. `uniforms.md`: "Team members wear a green apron…"), restart, and ask about it.
2. Change the chunk size to 50, then 400. How many chunks do you get? Do the answers change?
3. Set `similarityThreshold` to 0.7. Which handbook questions stop working? Then try 0.3: what happens to Java questions?
4. Ask "Can I bring my dog to work?" five times. How often does Chai say it doesn't know?
5. Remove `.allowEmptyContext(true)`, restart, and ask "What is a Java record?". What does Chai say now, and why?
6. Tell Chai "My name is Emma.", restart the app, and ask "What's my name?". Then look at the `spring_ai_chat_memory` table in `psql`.

## Going further
- **Show your sources:** the retrieved chunks are in the response context under `RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT`
  (read them with `.call().chatClientResponse()`), so a page could show "from leave-policy.md".
- **Better follow-up questions:** query transformers such as `CompressionQueryTransformer` rewrite "And for part-timers?" using the chat history.
- **Other file types:** readers for PDF (`spring-ai-pdf-document-reader`), Markdown, HTML and, via Apache Tika, many more.
- **Production:** load documents once (a job or an admin endpoint), not at every start; turn off
  `remove-existing-vector-store-table`; filter by metadata; keep passwords out of `application.properties` (environment variables).

## Next episode
Chai can read now, but it can't **do** anything: ask it to book a day off and it can only talk about it. In the next episode,
Chai learns to use tools.

## Sources (official pages)
- Spring AI reference, RAG (`RetrievalAugmentationAdvisor`, `ContextualQueryAugmenter`, `allowEmptyContext`): <https://docs.spring.io/spring-ai/reference/api/retrieval-augmented-generation.html>
- Spring AI reference, PGvector: <https://docs.spring.io/spring-ai/reference/api/vectordbs/pgvector.html>
- Spring AI reference, ETL pipeline (`TextReader`, `TokenTextSplitter`): <https://docs.spring.io/spring-ai/reference/api/etl-pipeline.html>
- Spring AI reference, Ollama embeddings: <https://docs.spring.io/spring-ai/reference/api/embeddings/ollama-embeddings.html>
- Spring AI reference, chat memory (JDBC repository): <https://docs.spring.io/spring-ai/reference/api/chat-memory.html>
- pgvector: <https://github.com/pgvector/pgvector> · PostgreSQL downloads: <https://www.postgresql.org/download/>
- nomic-embed-text: <https://ollama.com/library/nomic-embed-text>
- Lewis et al., "Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks" (2020): <https://arxiv.org/abs/2005.11401>

## Links
- Website: <https://hereandnowai.com> · YouTube: <https://youtube.com/@hereandnow_ai>
- Code (MIT): <https://github.com/hereandnowai/spring-ai-tutorial> (folder `04-chatbot-documents`)

Spring is a trademark of Broadcom Inc. and/or its subsidiaries. Java is a trademark of Oracle. PostgreSQL is a trademark of the
PostgreSQL Community Association. Docker is a trademark of Docker, Inc. Other names are trademarks of their owners. HERE AND NOW AI
is not affiliated with them.
