package com.hereandnowai.spring_ai_chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

// The REAL thing: the whole app with Ollama, PostgreSQL (the handbook) and the MCP server.
// Slow (seconds per test) and the model is a little random, so it is tagged "ollama" and skipped by ./mvnw test.
// Run it with: ./mvnw test -Dgroups=ollama -DexcludedGroups=none
@Tag("ollama")
@SpringBootTest
class ChaiOllamaTest {

    @Autowired ChaiAgent agent;
    @Autowired ChatClient.Builder judge;   // the evaluators use the same local model as a judge

    String ask(String question) {
        String chatId = UUID.randomUUID().toString();   // a new chat for each test (a chat id has at most 36 characters)
        List<String> pieces = agent.answer(question, "complete beginner", chatId).collectList().block();
        String answer = String.join("", pieces);
        System.out.println("Q: " + question + "\nA: " + answer);
        return answer;
    }

    static Document handbookPage(String file) throws IOException {
        return new Document(new ClassPathResource("docs/" + file).getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void theRouterPicksTheRightRoute() {
        assertThat(agent.route("What is a Java record?", "(none)").route()).isEqualTo(ChaiAgent.Route.JAVA);
        assertThat(agent.route("What does our company's leave policy say?", "(none)").route()).isEqualTo(ChaiAgent.Route.HANDBOOK);
        assertThat(agent.route("Who closes on Friday?", "(none)").route()).isEqualTo(ChaiAgent.Route.CAFE_TOOLS);
    }

    @Test
    void aHandbookAnswerIsRelevant() throws IOException {
        String question = "Who is Pepper at Cloudberry Café?";
        String answer = ask(question);

        EvaluationResponse result = new RelevancyEvaluator(judge)
                .evaluate(new EvaluationRequest(question, List.of(handbookPage("cafe-faq.md")), answer));

        assertThat(result.isPass()).as("relevant to the question and the handbook").isTrue();
    }

    @Test
    void aHandbookAnswerIsBackedByTheHandbook() throws IOException {
        String answer = ask("How many days of paid annual leave do full-time team members get?");

        EvaluationResponse result = FactCheckingEvaluator.builder(judge).build()
                .evaluate(new EvaluationRequest(List.of(handbookPage("leave-policy.md")), answer));

        assertThat(answer).contains("25");
        assertThat(result.isPass()).as("every claim is in the leave policy").isTrue();
    }

    @Test
    void aMadeUpClaimIsCaught() throws IOException {
        // a control: if the judge says "yes" to this, the judge is useless
        String madeUp = "Full-time team members get 40 days of paid annual leave and a free parking space for their car.";

        EvaluationResponse result = FactCheckingEvaluator.builder(judge).build()
                .evaluate(new EvaluationRequest(List.of(handbookPage("leave-policy.md")), madeUp));

        assertThat(result.isPass()).as("the judge must reject a made-up claim").isFalse();
    }

    @Test
    void theRulesStillComeFromJava() {
        String answer = ask("I'm Liam. Can I have tomorrow off?");
        // not "yes": the MCP server's Java code refuses (2-week rule); the model only explains it
        assertThat(answer.toLowerCase()).containsAnyOf("refused", "too soon", "two weeks", "2 weeks");
    }
}
