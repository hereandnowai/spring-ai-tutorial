package com.hereandnowai.spring_ai_chat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

// A pretend AI model for unit tests: no Ollama, no waiting, the same answer every time.
// It looks at the system message to see WHO is asking (router, planner, worker, checker, tutor)
// and gives the scripted reply for that role. It also remembers every prompt, so a test can look at them.
class FakeChatModel implements ChatModel {

    final List<Prompt> prompts = new ArrayList<>();
    private final Map<String, Deque<String>> replies = new java.util.HashMap<>();

    // script a reply for a role: the role is a piece of text in the system message, e.g. "You sort the messages"
    FakeChatModel reply(String role, String... answers) {
        replies.computeIfAbsent(role, r -> new ArrayDeque<>()).addAll(List.of(answers));
        return this;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        String system = prompt.getSystemMessage().getText();
        for (var entry : replies.entrySet()) {
            if (system.contains(entry.getKey())) {
                Deque<String> answers = entry.getValue();
                // the last scripted answer is reused when the list runs out
                String text = answers.size() > 1 ? answers.poll() : answers.peek();
                return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
            }
        }
        throw new IllegalStateException("No scripted reply for this system message: " + system);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.just(call(prompt));   // a "stream" with one piece
    }

    // how many prompts had a system message with this text
    long count(String role) {
        return prompts.stream().filter(p -> p.getSystemMessage().getText().contains(role)).count();
    }
}
