# Notes: Spring AI episode 4 of 10 (Chai answers from your documents)

Extra details for the episode: versions, choices we made after testing, the honest numbers, Windows and Linux commands and the
project tree. Real outputs and timings: [`output.txt`](output.txt). The class handout is [`README.md`](README.md).

## Versions used
| Tool | Version |
|---|---|
| Java | 21 (our test: OpenJDK 21.0.10, Homebrew build; episode 1 installed Eclipse Temurin 21; any Java 21 works) |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0-M1, as start.spring.io wrote it into `pom.xml` in episode 1 |
| New libraries | `spring-ai-starter-vector-store-pgvector` 2.1.0-M1 (brings the PostgreSQL JDBC driver), `spring-ai-rag` 2.1.0-M1 (both from the Spring AI BOM) |
| Removed library | `com.h2database:h2` (the chat memory moves into PostgreSQL) |
| Ollama / chat model | 0.32.13 / `qwen3.5:4b` (`think=false`, `num-ctx=8192`, `temperature=0.7`, all from episode 1) |
| Embedding model | `nomic-embed-text` (274 MB; 768 numbers per text; <https://ollama.com/library/nomic-embed-text>) |
| PostgreSQL | 18.7 (Homebrew `postgresql@18`, **port 5433**) |
| pgvector | 0.8.2 (Homebrew; a fresh `brew install pgvector` may give a newer 0.8.x, which is fine) |
| Node.js / Vite / React | v26.13.0 / 8.3.8 / 19.3.1 (the chat page does not change) |
| Ports | 8080 (Spring), 5173 (Vite), 5433 (PostgreSQL), 11434 (Ollama) |
| Database | `chai`, owned by the user `chai`, password `chai` (demo only) |

## What each step changes (the files here are the finished state after step 14)
- Steps 1–3: nothing (recap, open the folder, the idea).
- Step 4: `ollama pull nomic-embed-text` (nothing in the project).
- Steps 5–7: install PostgreSQL 18 + pgvector, create the user `chai`, the database `chai`, and `CREATE EXTENSION vector` (as the administrator).
- Step 8: `pom.xml`: **+** `spring-ai-starter-vector-store-pgvector`, **+** `spring-ai-rag`, **−** `h2` (no versions: the BOM picks them).
- Step 9: `application.properties`: the H2 block is replaced by: `spring.ai.ollama.embedding.model=nomic-embed-text`; `spring.datasource.url=jdbc:postgresql://localhost:5433/chai`,
  `username=chai`, `password=chai`; `spring.ai.chat.memory.repository.jdbc.initialize-schema=always` (kept); `spring.ai.vectorstore.pgvector.initialize-schema=true`,
  `dimensions=768`, `remove-existing-vector-store-table=true`.
- Step 10: new folder `src/main/resources/docs/` with `leave-policy.md`, `shifts-and-breaks.md`, `staff-perks.md`, `cafe-faq.md` (Cloudberry Café, a made-up coffee shop).
- Step 11: new `HandbookLoader.java` (an `ApplicationRunner`: `TextReader` → `TokenTextSplitter` (100 tokens) → `vectorStore.add`), run, look inside with `psql`.
- Step 12: `ChatController.java`: imports, a field `RetrievalAugmentationAdvisor handbook`, a third constructor parameter `VectorStore vectorStore`, the advisor
  built in the constructor, and one line in `/stream`: `.advisors(handbook)` right after `.advisors(memory)`.
- Steps 13–14: no code; tests in the chat page.
- Restart the Spring app (`Ctrl+C`, `./mvnw spring-boot:run`) after each Java, `pom.xml`, `.properties` or `docs/*.md` change; the chat page (Vite) keeps running.

## Choices we made after testing (deviations from the plan)
1. **`RetrievalAugmentationAdvisor`, not `QuestionAnswerAdvisor`.** Spring AI has two ready-made RAG advisors. `QuestionAnswerAdvisor`
   (in `spring-ai-vector-store-advisor`) always tells the model to answer only from the retrieved context, and has no option for "nothing
   was found" (its builder in 2.1.0-M1: `promptTemplate`, `searchRequest`, `protectFromBlocking`, `scheduler`, `order`). In Chai, that would
   turn every Java question into "I can't answer". `RetrievalAugmentationAdvisor` (module `spring-ai-rag`) with
   `ContextualQueryAugmenter.builder().allowEmptyContext(true)` passes the question through unchanged when no chunk is close enough, so Chai
   is still a Java tutor and also knows the handbook.
2. **One database for everything.** Spring Boot auto-configures one `DataSource`. Keeping the H2 file for the memory and adding
   PostgreSQL for the vectors would need a second, hand-written `DataSource` and vector store bean. Instead, the chat memory table
   (`spring_ai_chat_memory`) moves into the same PostgreSQL database: `initialize-schema=always` creates it there (the JDBC repository picks
   the PostgreSQL dialect by itself). The H2 library leaves `pom.xml`. The old `chai-memory.mv.db` file is no longer used (delete it if you
   like; the two `.gitignore` lines stay, harmless). Old conversations in that file do not move over.
3. **`remove-existing-vector-store-table=true` (demo flag).** The loader runs at every start; without the flag the chunks would be stored
   again at every start (duplicates). With it, every start begins with an empty `vector_store` table and reads the handbook again: edit a
   file, restart, done. The memory table is not affected. In a real app: load once (a job or an admin endpoint) and turn the flag off.
4. **Threshold 0.5, top 4, from measured scores** (`output.txt`, "Similarity scores"): handbook questions had a best score of 0.55–0.82;
   Java and other questions 0.38–0.45 ("What is a Java record?" 0.406, "What is a variable?" 0.441, "What's my name?" 0.380,
   "Who won the 2022 football World Cup?" 0.398). 0.5 separates them on this handbook. Other documents may need another value: check.
5. **`tutor.st` did not change.** We planned one extra line ("you also answer handbook questions"), but Chai answered the handbook
   questions without it (4 of 4), so the job description stays as it was.
6. **The chat page (`App.jsx`) did not change.** Same `/stream` address, same chat id: the advisor does the work on the server.
7. **Chunk size 100 tokens.** `TokenTextSplitter`'s default is 800 tokens; our files are tiny (110–180 words), so 100 gives 2–3 chunks per
   file (9 in total) and each chunk is about one or two sections.

## Honest numbers (details in output.txt)
- Episode 3 code: the leave policy question: didn't know, 4 of 4. "Who is Pepper at Cloudberry Café?": invented, 4 of 4 (a robot barista, a
  Harry Potter character, a character from a book series, a learning guide).
- Episode 4 code: the leave policy from the handbook 4 of 4, with small mix-ups in 2 (e.g. "Ask Olivia or Noah"; only Olivia approves leave).
  Pepper: the café's cat, 4 of 4. "What is a Java record?": answered as a tutor, 4 of 4. Interns (not in the handbook): "the handbook
  doesn't say", 4 of 4. "Can I bring my dog to work?" (not in the handbook): honest 2 of 4, hedged once ("Yes, you can … please confirm"),
  invented a rule once ("dogs are allowed in the café during opening hours"). A small model doesn't always follow the rules: check answers
  that matter.
- Memory and RAG together: "My name is Emma." → handbook questions → "What's my name?" → Emma, 2 of 2. The memory stores the plain question,
  not the handbook text. After a restart (memory in PostgreSQL): remembered 4 of 5.
- Speed, normal: first words 0.33–1.2 s (3.1 s for the first question after a start, when Ollama loads the model). The search itself is a
  few milliseconds. Chat model on the CPU only: first words 7.7–12.6 s, done 12–16 s. The embedding model stayed on the GPU in our CPU-only
  run (`--spring.ai.ollama.embedding.num-gpu=0` had no effect on this version); it is tiny (274 MB) and only embeds one short question per
  message.
- Loader: "Stored 9 chunks from 4 files in pgvector" about 0.5–0.8 s after `Started …` (1.2 s on the very first start).

## Things to know
- **Wait for `Stored 9 chunks …`** in the log before asking: Spring Boot prints `Started …` before the loader runs.
- `nomic-embed-text` must be pulled (`ollama pull nomic-embed-text`), and `spring.ai.ollama.embedding.model` must name it; otherwise Spring AI
  asks Ollama for its default embedding model (`mxbai-embed-large`) and fails if it isn't there (seen in the earlier stand-alone RAG test).
- `dimensions=768` must match the embedding model. Change the model → change the number (and restart: the demo flag recreates the table).
- `CREATE EXTENSION vector` needs the administrator once per database; the user `chai` can't (`permission denied … Must be superuser`).
  Spring AI also creates `hstore` and `uuid-ossp`; those are trusted extensions, so the owner `chai` may create them.
- pgvector must be built for **your** PostgreSQL major version. The Homebrew `pgvector` is built for `postgresql@18` and `@19` only; an
  older PostgreSQL (e.g. 14) on the same Mac says `extension "vector" is not available`.
- `psql` on a Mac: `postgresql@18` is keg-only, so use `/opt/homebrew/opt/postgresql@18/bin/psql` (Intel Macs: `/usr/local/opt/postgresql@18/bin/psql`).
- The table Spring AI creates: `public.vector_store (id uuid, content text, metadata json, embedding vector(768))` + an HNSW index
  (`vector_cosine_ops`). Score = 1 − cosine distance (pgvector operator `<=>`).
- What the advisor adds to the question (Spring AI 2.1.0-M1, `ContextualQueryAugmenter` default, read from the library): see README step 12.
- Follow-up questions that don't repeat the topic ("And for part-timers?") are searched on their own words only. Spring AI has query
  transformers for this (e.g. `CompressionQueryTransformer`); not used here.
- `npm run lint` in `chat-ui` shows the same 2 harmless warnings as in episodes 2 and 3.

## Windows equivalents
Not run on Windows (no Windows machine); these are the standard equivalents and the official installers' steps.

| macOS / Linux | Windows (PowerShell) |
|---|---|
| `ollama pull nomic-embed-text`, `ollama list` | same |
| `brew install postgresql@18` + `port = 5433` | installer from <https://www.postgresql.org/download/windows/> (by EDB): password for `postgres`, **port 5433** |
| `brew install pgvector` | build it (pgvector README: Visual Studio "Desktop development with C++", *x64 Native Tools Command Prompt for VS* as administrator, `nmake /F Makefile.win`, `nmake /F Makefile.win install`) **or** Docker Desktop with `pgvector/pgvector:pg18` |
| `brew services run postgresql@18` | the installer registers the service `postgresql-x64-18` (starts automatically; *Services* app to start/stop) |
| `/opt/homebrew/opt/postgresql@18/bin/psql -p 5433 -d postgres` | `& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -p 5433 -d postgres` |
| `PGPASSWORD=chai psql -h localhost -p 5433 -U chai -d chai` | `$env:PGPASSWORD="chai"; & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -p 5433 -U chai -d chai` |
| `cd spring-ai-chat` then `./mvnw spring-boot:run` | `cd spring-ai-chat` then `.\mvnw.cmd spring-boot:run` (Command Prompt: `mvnw spring-boot:run`) |
| CPU only: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0` | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.ai.ollama.chat.num-gpu=0"` |
| `cd chat-ui` then `npm run dev` | same (`npm.cmd run dev` if PowerShell says running scripts is disabled) |
| `src/main/resources/docs/leave-policy.md` | `src\main\resources\docs\leave-policy.md` |
| Stop an app: `Ctrl+C` | `Ctrl+C` (answer `Y` to "Terminate batch job?") |
| Port check: `lsof -i :5433` | `netstat -ano \| findstr :5433` |
| Starting fresh: copy `03-chatbot-memory` to `~/Desktop/my-first-chatbot` | copy it to `C:\Users\<you>\Desktop\my-first-chatbot` |

**Docker on any OS** (Docker Desktop must be running; this replaces steps 5 and 6 and most of 7):
```bash
docker run -d --name chai-db -p 5433:5432 -e POSTGRES_USER=chai -e POSTGRES_PASSWORD=chai -e POSTGRES_DB=chai pgvector/pgvector:pg18
docker exec -it chai-db psql -U chai -d chai -c "CREATE EXTENSION IF NOT EXISTS vector;"
docker stop chai-db      # later: docker start chai-db ; remove: docker rm chai-db
```
(Inside the container `chai` is the administrator, so it may create the extension.) If you also installed PostgreSQL with the
Windows installer on port 5433, the two clash: use one or the other.

**Linux (Ubuntu/Debian)**, from <https://www.postgresql.org/download/linux/ubuntu/> and the pgvector README:
```bash
sudo apt install -y postgresql-common
sudo /usr/share/postgresql-common/pgdg/apt.postgresql.org.sh
sudo apt update
sudo apt install postgresql-18 postgresql-18-pgvector
sudo sed -i 's/^port = .*/port = 5433/' /etc/postgresql/18/main/postgresql.conf && sudo systemctl restart postgresql
sudo -u postgres psql -p 5433 -d postgres -c "CREATE ROLE chai LOGIN PASSWORD 'chai';"
sudo -u postgres psql -p 5433 -d postgres -c "CREATE DATABASE chai OWNER chai;"
sudo -u postgres psql -p 5433 -d chai     -c "CREATE EXTENSION IF NOT EXISTS vector;"
```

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
│   │   │   │   ├── ChatController.java              (changed: step 12)
│   │   │   │   ├── HandbookLoader.java              (new: step 11)
│   │   │   │   ├── Quiz.java                        (unchanged)
│   │   │   │   ├── QuizQuestion.java                (unchanged)
│   │   │   │   ├── Recipe.java                      (unchanged)
│   │   │   │   └── SpringAiChatApplication.java
│   │   │   └── resources
│   │   │       ├── docs                             (new: step 10)
│   │   │       │   ├── cafe-faq.md
│   │   │       │   ├── leave-policy.md
│   │   │       │   ├── shifts-and-breaks.md
│   │   │       │   └── staff-perks.md
│   │   │       ├── prompts/quiz.st, prompts/tutor.st (unchanged)
│   │   │       ├── static, templates
│   │   │       └── application.properties           (changed: step 9)
│   │   └── test/java/com/hereandnowai/spring_ai_chat/SpringAiChatApplicationTests.java
│   ├── .gitattributes, .gitignore, HELP.md, mvnw, mvnw.cmd
│   ├── chai-memory.mv.db                             (episode 3's H2 file, if you have it: no longer used; ignored by Git, not in this repo)
│   └── pom.xml                                       (changed: step 8)
└── chat-ui                                           (unchanged)
    ├── public, src/assets, src/App.css, src/index.css, src/main.jsx, src/App.jsx
    ├── index.html, package.json, package-lock.json, vite.config.js, README.md, .gitignore, .oxlintrc.json
    └── PROMPT.md, PROMPT-2.md                        (episodes 1 and 2's prompts, for reference)
```
Note: `SpringAiChatApplicationTests` starts the whole app, so `./mvnw test` / `./mvnw package` now needs PostgreSQL and Ollama running.
`./mvnw spring-boot:run` doesn't run tests.

## How the tests were run (for re-runs)
- Java 21 with `JAVA_HOME` pointed at it (the Mac's own default is Java 25).
- PostgreSQL 18 started with `brew services run postgresql@18` (port 5433 set in `postgresql.conf`), database created as in README step 7.
- Each mode: `ollama stop qwen3.5:4b`, then start the app with `./mvnw spring-boot:run [-Dspring-boot.run.arguments=…]`, wait for `Stored 9 chunks`.
- Chat page: `npm run dev`, headless Chromium at 1920×1080, a fresh page per session (so its own chat id): type, press Enter, check the
  answer bubble every 50 ms (first words), screenshot when the Send button comes back (done).
- Restart tests: `curl` with a fixed `chatId`, Ctrl+C equivalent, start again, ask again.
- Similarity scores: a small script embedded each question with `nomic-embed-text` (Ollama's `/api/embed`) and compared it with the 9 stored
  embeddings (cosine similarity), i.e. the same numbers the retriever uses.
- All apps stopped and `ollama stop qwen3.5:4b` at the end.
