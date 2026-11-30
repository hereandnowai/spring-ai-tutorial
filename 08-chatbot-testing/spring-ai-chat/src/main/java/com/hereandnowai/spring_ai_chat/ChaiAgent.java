package com.hereandnowai.spring_ai_chat;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

// Chai as a small AGENT. For every message it
//   1. ROUTES: decides what kind of message it is (Java, handbook, one café tool, or a bigger task),
// and for a bigger task it
//   2. PLANS: splits it into its parts, at most 3 steps,
//   3. ACTS: does the steps one by one with the café tools,
//   4. ANSWERS from the step results,
//   5. CHECKS its own answer (evaluator) and fixes it once if needed (optimizer).
@Service
public class ChaiAgent {

    private static final Logger log = LoggerFactory.getLogger(ChaiAgent.class);
    private static final int MAX_STEPS = 3;   // safety limit: a plan never has more steps
    private static final int MAX_FIXES = 1;   // safety limit: fix an answer at most once

    // The four routes, and the router's decision as a Java object (structured output, like the quiz)
    public enum Route { JAVA, HANDBOOK, CAFE_TOOLS, TASK }
    public record RouteDecision(Route route, String reason) {}
    public record Plan(List<String> steps) {}
    public record Review(boolean answersEveryPart, boolean onlyUsesFacts, String problem) {
        boolean pass() { return answersEveryPart && onlyUsesFacts; }   // Java decides: both checks must say yes
    }

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final MessageChatMemoryAdvisor memory;
    private final RetrievalAugmentationAdvisor handbook;
    private final ToolCallbackProvider cafeTools;
    private final Resource tutorPrompt;
    private final Resource routerPrompt;
    private final Resource plannerPrompt;
    private final Resource reviewerPrompt;

    public ChaiAgent(ChatClient.Builder builder, ChatMemory chatMemory, VectorStore vectorStore,
            ToolCallbackProvider cafeTools,
            @Value("classpath:/prompts/handbook.st") Resource handbookPrompt,
            @Value("classpath:/prompts/tutor.st") Resource tutorPrompt,
            @Value("classpath:/prompts/router.st") Resource routerPrompt,
            @Value("classpath:/prompts/planner.st") Resource plannerPrompt,
            @Value("classpath:/prompts/reviewer.st") Resource reviewerPrompt) {
        this.chatClient = builder.defaultAdvisors(SafePromptLog.advisor()).build();   // episode 8: log every call, safely
        this.chatMemory = chatMemory;
        this.memory = MessageChatMemoryAdvisor.builder(chatMemory).build();
        this.cafeTools = cafeTools;
        this.tutorPrompt = tutorPrompt;
        this.routerPrompt = routerPrompt;
        this.plannerPrompt = plannerPrompt;
        this.reviewerPrompt = reviewerPrompt;
        // The same handbook advisor as in episodes 4-6 (moved here from ChatController)
        this.handbook = RetrievalAugmentationAdvisor.builder()
                .documentRetriever(VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .similarityThreshold(0.5)
                        .topK(4)
                        .build())
                .queryAugmenter(ContextualQueryAugmenter.builder()
                        .promptTemplate(new PromptTemplate(handbookPrompt))
                        .allowEmptyContext(true)
                        .build())
                .build();
    }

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

    // The simple routes: one streamed answer, like /stream in episode 6, with only what this route needs
    private Flux<String> reply(String question, String level, String chatId, boolean useHandbook, boolean useTools) {
        ChatClient.ChatClientRequestSpec request = chatClient.prompt()
                .system(s -> s.text(tutorPrompt).param("level", level))
                .user(question)
                .advisors(memory)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId));
        if (useHandbook) {
            request = request.advisors(handbook);
        }
        if (useTools) {
            request = request.toolCallbacks(cafeTools);
        }
        return request.stream().content();
    }

    // The TASK route: plan, act, answer, check. Each line we send with sink.next(...) appears in the chat page.
    private Flux<String> task(String question, String level, String chatId, String history) {
        return Flux.<String>create(sink -> {
            Plan plan = plan(question, history);                                  // 2. PLAN
            List<String> steps = plan.steps().stream().limit(MAX_STEPS).toList();
            log.info("AGENT plan: {}", steps);
            StringBuilder planText = new StringBuilder("Plan:\n");
            for (int i = 0; i < steps.size(); i++) {
                planText.append(i + 1).append(". ").append(steps.get(i)).append("\n");
            }
            sink.next(planText.append("\n").toString());

            List<String> results = new ArrayList<>();                             // 3. ACT, one step at a time
            for (int i = 0; i < steps.size(); i++) {
                String result = act(question, history, steps.get(i), results);
                log.info("AGENT step {} result: {}", i + 1, result);
                results.add("Step " + (i + 1) + " (" + steps.get(i) + "): " + result);
                sink.next("Step " + (i + 1) + " done.\n");
            }

            String draft = write(question, level, results, null);                // 4. ANSWER
            for (int fix = 0; fix <= MAX_FIXES; fix++) {
                Review review = review(question, results, draft);                 // 5. CHECK
                log.info("AGENT check {}: {}", fix + 1, review);
                if (review.pass()) {
                    sink.next("Checked: OK.\n\n");
                    break;
                }
                if (fix == MAX_FIXES) {
                    sink.next("Checked: still not sure, please double-check.\n\n");
                    break;
                }
                sink.next("Checked: fixing: " + review.problem() + "\n");
                draft = write(question, level, results, review.problem());     // 6. FIX (optimizer)
            }
            sink.next(draft);
            // remember the question and the final answer, like the memory advisor does for the other routes
            chatMemory.add(chatId, List.of(new UserMessage(question), new AssistantMessage(draft)));
            sink.complete();
        }).subscribeOn(Schedulers.boundedElastic());   // the steps wait for the model: run them off the web thread
    }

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

    // 4. ANSWER (and 6. FIX): write the reply from the step results only
    private String write(String question, String level, List<String> results, String feedback) {
        String user = "Request: " + question + "\n\nResults of the steps (the only facts you may use):\n"
                + String.join("\n", results)
                + "\n\nWrite the reply to the request. Answer every part of it. Don't add facts that are not in the results. No Java code.";
        if (feedback != null) {
            user += "\nA checker found this problem in your last reply; fix it: " + feedback;
        }
        return chatClient.prompt()
                .system(s -> s.text(tutorPrompt).param("level", level))
                .user(user)
                .call()
                .content();
    }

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

    // The last few messages of this chat as plain text (the router and the planner need names and follow-ups)
    private String history(String chatId) {
        List<Message> messages = chatMemory.get(chatId);
        List<Message> last = messages.subList(Math.max(0, messages.size() - 6), messages.size());
        StringBuilder text = new StringBuilder();
        for (Message m : last) {
            text.append(m instanceof UserMessage ? "User: " : "Chai: ").append(m.getText()).append("\n");
        }
        return text.isEmpty() ? "(none)" : text.toString();
    }
}
