package com.hereandnowai.spring_ai_chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;

// Fast unit tests for the agent's Java logic: a fake model, an in-memory chat memory,
// no Ollama, no PostgreSQL, no MCP server. Each test runs in milliseconds.
class ChaiAgentTest {

    static final String ROUTER = "You sort the messages";
    static final String PLANNER = "You plan the work";
    static final String WORKER = "Chai's helper";
    static final String CHECKER = "You check an answer";
    static final String TUTOR = "You are Chai, a friendly Java tutor";

    FakeChatModel model = new FakeChatModel();
    ChatMemory chatMemory = MessageWindowChatMemory.builder().build();   // in memory: forgets at the end of the test

    ChaiAgent agent() {
        VectorStore noHandbook = mock(VectorStore.class);                 // finds nothing
        ToolCallbackProvider noTools = () -> new ToolCallback[0];         // no café tools
        return new ChaiAgent(ChatClient.builder(model), chatMemory, noHandbook, noTools,
                new ClassPathResource("prompts/handbook.st"), new ClassPathResource("prompts/tutor.st"),
                new ClassPathResource("prompts/router.st"), new ClassPathResource("prompts/planner.st"),
                new ClassPathResource("prompts/reviewer.st"));
    }

    String ask(ChaiAgent agent, String question) {
        return String.join("", agent.answer(question, "complete beginner", "test-chat").collectList().block());
    }

    @Test
    void javaQuestionGoesStraightToTheTutor() {
        model.reply(ROUTER, """
                {"route":"JAVA","reason":"a Java question"}""")
             .reply(TUTOR, "A record is a short way to write a data class.");

        String answer = ask(agent(), "What is a Java record?");

        assertThat(answer).isEqualTo("A record is a short way to write a data class.");
        assertThat(model.count(PLANNER)).isZero();                        // no plan for a simple question
        assertThat(model.prompts).hasSize(2);                             // the router + the tutor: 2 model calls
    }

    @Test
    void taskIsPlannedDoneStepByStepAndChecked() {
        model.reply(ROUTER, """
                {"route":"TASK","reason":"one part depends on the other"}""")
             .reply(PLANNER, """
                {"steps":["Book 18 December off","Tell me who closes that day"]}""")
             .reply(WORKER, "Sent: leave request LR-1001.", "Emma and Lucas close that day.")
             .reply(TUTOR, "Your request was sent. Emma and Lucas close that day.")
             .reply(CHECKER, """
                {"answersEveryPart":true,"onlyUsesFacts":true,"problem":""}""");

        String answer = ask(agent(), "I'm Emma. Book 18 December off and tell me who closes that day.");

        assertThat(answer).startsWith("Plan:\n1. Book 18 December off\n2. Tell me who closes that day\n");
        assertThat(answer).contains("Step 1 done.", "Step 2 done.", "Checked: OK.");
        assertThat(answer).endsWith("Your request was sent. Emma and Lucas close that day.");
        assertThat(model.count(WORKER)).isEqualTo(2);                     // one worker call per step
        // the memory keeps only the question and the final answer (not the plan)
        assertThat(chatMemory.get("test-chat")).hasSize(2);
        assertThat(chatMemory.get("test-chat").get(1).getText()).isEqualTo("Your request was sent. Emma and Lucas close that day.");
    }

    @Test
    void aFailedCheckGetsOneFix() {
        model.reply(ROUTER, """
                {"route":"TASK","reason":"test"}""")
             .reply(PLANNER, """
                {"steps":["Book 18 December off"]}""")
             .reply(WORKER, "Refused: too soon.")
             .reply(TUTOR, "Your day off is booked!", "Sorry, that day was refused: it is too soon.")
             .reply(CHECKER, """
                {"answersEveryPart":true,"onlyUsesFacts":false,"problem":"It says booked, but it was refused."}""", """
                {"answersEveryPart":true,"onlyUsesFacts":true,"problem":""}""");

        String answer = ask(agent(), "Book 18 December off.");

        assertThat(answer).contains("Checked: fixing: It says booked, but it was refused.", "Checked: OK.");
        assertThat(answer).endsWith("Sorry, that day was refused: it is too soon.");
        assertThat(model.count(TUTOR)).isEqualTo(2);                      // the first draft and one fix
    }

    @Test
    void neverMoreThanOneFix() {
        model.reply(ROUTER, """
                {"route":"TASK","reason":"test"}""")
             .reply(PLANNER, """
                {"steps":["Book 18 December off"]}""")
             .reply(WORKER, "Refused: too soon.")
             .reply(TUTOR, "Booked!")
             .reply(CHECKER, """
                {"answersEveryPart":true,"onlyUsesFacts":false,"problem":"Wrong."}""");   // always fails

        String answer = ask(agent(), "Book 18 December off.");

        assertThat(answer).contains("Checked: still not sure, please double-check.");
        assertThat(model.count(CHECKER)).isEqualTo(2);                    // MAX_FIXES = 1: two checks, then stop
    }

    @Test
    void aPlanIsCutAfterThreeSteps() {
        model.reply(ROUTER, """
                {"route":"TASK","reason":"test"}""")
             .reply(PLANNER, """
                {"steps":["one","two","three","four","five"]}""")
             .reply(WORKER, "done")
             .reply(TUTOR, "All done.")
             .reply(CHECKER, """
                {"answersEveryPart":true,"onlyUsesFacts":true,"problem":""}""");

        String answer = ask(agent(), "Do five things.");

        assertThat(answer).contains("3. three").doesNotContain("4. four");
        assertThat(model.count(WORKER)).isEqualTo(3);                     // MAX_STEPS = 3
    }

    @Test
    void anEmptyRouterAnswerFallsBackToTheHandbookRoute() {
        model.reply(ROUTER, "{}")
             .reply(TUTOR, "Here is what I know.");

        String answer = ask(agent(), "Hmm?");

        assertThat(answer).isEqualTo("Here is what I know.");
        assertThat(model.count(PLANNER)).isZero();
    }

    @Test
    void historyIsSentToTheRouterForFollowUps() {
        chatMemory.add("test-chat", List.of(
                new org.springframework.ai.chat.messages.UserMessage("My name is Emma. Book 22 December off."),
                new org.springframework.ai.chat.messages.AssistantMessage("Sent.")));
        model.reply(ROUTER, """
                {"route":"CAFE_TOOLS","reason":"a follow-up leave request"}""")
             .reply(TUTOR, "Tomorrow is too soon.");

        ask(agent(), "And tomorrow too?");

        String routerQuestion = model.prompts.getFirst().getUserMessage().getText();
        assertThat(routerQuestion).contains("User: My name is Emma. Book 22 December off.", "New message: And tomorrow too?");
    }
}
