package com.hereandnowai.spring_ai_chat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Starts the whole app: needs Ollama, PostgreSQL and the MCP server, so it is tagged "ollama" (episode 8)
@Tag("ollama")
@SpringBootTest
class SpringAiChatApplicationTests {

	@Test
	void contextLoads() {
	}

}
