package com.hereandnowai.spring_ai_chat;

import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@CrossOrigin(origins = "http://localhost:5173") // let our React page (Vite dev server) call this app
public class ChatController {

    private final ChatClient chatClient;
    private final MessageChatMemoryAdvisor memory;   // Chai's notepad: re-sends the earlier messages
    private final RetrievalAugmentationAdvisor handbook;   // Chai's library: finds the right handbook pages
    private final ToolCallbackProvider cafeTools;    // Chai's toolbox: the café's tools, from the MCP server

    // The job description lives in its own file, with a blank to fill in: {level}
    @Value("classpath:/prompts/tutor.st")
    private Resource tutorPrompt;

    // The quiz prompt has two blanks: {topic} and {count}
    @Value("classpath:/prompts/quiz.st")
    private Resource quizPrompt;

    // Spring AI hands us a ready-made builder, already set up for Ollama
    // ...and a ChatMemory (Spring AI makes one for us: it keeps the last 20 messages)
    // ...and the VectorStore: our handbook chunks in PostgreSQL + pgvector
    // ...and the café's tools from the MCP server (the MCP client starter connects and lists them for us)
    public ChatController(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
            ToolCallbackProvider cafeTools, @Value("classpath:/prompts/handbook.st") Resource handbookPrompt) {
        this.chatClient = builder.build();
        this.cafeTools = cafeTools;
        this.memory = MessageChatMemoryAdvisor.builder(chatMemory).build();
        this.handbook = RetrievalAugmentationAdvisor.builder()
                .documentRetriever(VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .similarityThreshold(0.5)   // only chunks that are close enough in meaning
                        .topK(4)                    // at most the 4 closest chunks
                        .build())
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .promptTemplate(new PromptTemplate(handbookPrompt))   // our own wording: pages AND tools
                        .allowEmptyContext(true)    // nothing found? Chai answers like before
                        .build())
                .build();
    }

    // 1. Ask a question, get the answer as text:  /chat?q=...
    @GetMapping("/chat")
    public String chat(@RequestParam String q) {
        return chatClient.prompt()   // start a new prompt
                .user(q)             // our question
                .call()              // send it to the model and wait
                .content();          // the answer, as text
    }

    // 2. Get a Java object back instead of text:  /recipe?dish=...
    @GetMapping("/recipe")
    public Recipe recipe(@RequestParam String dish) {
        return chatClient.prompt()
                .user("Give me a simple recipe for " + dish)
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT) // ask Ollama to answer in exactly this shape
                .call()
                .entity(Recipe.class);   // turn the answer into a Recipe
    }

    // 3. Stream the answer piece by piece, as it is written:  /stream?q=...
    //    Chai's job description comes from tutor.st, with {level} filled in:  /stream?q=...&level=...
    @GetMapping("/stream")
    public Flux<String> stream(@RequestParam String q,
            @RequestParam(defaultValue = "complete beginner") String level,
            @RequestParam(defaultValue = "default") String chatId) {
        return chatClient.prompt()
                .system(s -> s.text(tutorPrompt).param("level", level))   // the system message, blank filled in
                .user(q)
                .advisors(memory)                                                // remember this chat
                .advisors(handbook)                                              // look in the handbook first
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))      // whose conversation
                .toolCallbacks(cafeTools)                                        // the tools Chai may use (via MCP)
                .stream()            // don't wait for the whole answer
                .content();          // a stream (Flux) of small text pieces
    }

    // 4. A quiz, as Java objects:  /quiz?topic=...&count=3
    @GetMapping("/quiz")
    public Quiz quiz(@RequestParam String topic,
            @RequestParam(defaultValue = "3") int count) {
        Quiz quiz = chatClient.prompt()
                .user(u -> u.text(quizPrompt)
                        .param("topic", topic)
                        .param("count", count))
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT) // answer in exactly the Quiz shape
                .call()
                .entity(Quiz.class);
        // Our own check: every answerIndex must point at a real option
        for (QuizQuestion q : quiz.questions()) {
            if (q.answerIndex() < 0 || q.answerIndex() >= q.options().size()) {
                throw new IllegalStateException(
                    "The AI marked an answer that doesn't exist. Please try again.");
            }
        }
        return quiz;
    }
}
