package com.hereandnowai.spring_ai_chat;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.model.ChatResponse;

// Episode 8: log every model call, but SAFELY: only the user's text and the answer, shortened,
// with e-mail addresses and phone numbers masked. (Prompts can contain personal data: never log them in full.)
public final class SafePromptLog {

    private static final int MAX = 120;   // characters we keep

    private SafePromptLog() {
    }

    // Spring AI's SimpleLoggerAdvisor, with our own "what to print" (it logs at DEBUG level)
    public static SimpleLoggerAdvisor advisor() {
        return SimpleLoggerAdvisor.builder()
                .requestToString(SafePromptLog::describe)
                .responseToString(SafePromptLog::describe)
                .build();
    }

    static String describe(ChatClientRequest request) {
        if (request == null) return "";
        String user = request.prompt().getUserMessage().getText();
        return "user=\"" + mask(shorten(user)) + "\" messages=" + request.prompt().getInstructions().size();
    }

    static String describe(ChatResponse response) {
        if (response == null || response.getResult() == null) return "";
        String text = response.getResult().getOutput().getText();
        boolean toolCall = response.hasToolCalls();
        return toolCall ? "tool call(s) requested" : "answer=\"" + mask(shorten(text)) + "\"";
    }

    // emma@example.com -> [email], +44 7700 900123 -> [phone]
    static String mask(String text) {
        if (text == null) return "";
        return text.replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "[email]")
                .replaceAll("\\+?\\d(?:[ ()-]?\\d){8,}", "[phone]");   // 9 or more digits
    }

    static String shorten(String text) {
        if (text == null) return "";
        String oneLine = text.replaceAll("\\s+", " ").strip();
        return oneLine.length() <= MAX ? oneLine : oneLine.substring(0, MAX) + "…";
    }
}
