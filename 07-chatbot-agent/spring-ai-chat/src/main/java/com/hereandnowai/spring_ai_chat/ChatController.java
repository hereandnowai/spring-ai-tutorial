package com.hereandnowai.spring_ai_chat;

import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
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
    private final ChaiAgent agent;                   // episode 7: Chai the agent answers the chat page

    // The quiz prompt has two blanks: {topic} and {count}
    @Value("classpath:/prompts/quiz.st")
    private Resource quizPrompt;

    // Spring AI hands us a ready-made builder, already set up for Ollama
    // ...and our ChaiAgent (it has the memory, the handbook and the café tools now)
    public ChatController(ChatClient.Builder builder, ChaiAgent agent) {
        this.chatClient = builder.build();
        this.agent = agent;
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

    // 3. The chat page:  /stream?q=...&level=...&chatId=...
    //    Episode 7: the agent decides how to answer (route), and plans and checks bigger tasks
    @GetMapping("/stream")
    public Flux<String> stream(@RequestParam String q,
            @RequestParam(defaultValue = "complete beginner") String level,
            @RequestParam(defaultValue = "default") String chatId) {
        return agent.answer(q, level, chatId);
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
