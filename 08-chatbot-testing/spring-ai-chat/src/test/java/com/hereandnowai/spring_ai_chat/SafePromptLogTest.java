package com.hereandnowai.spring_ai_chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SafePromptLogTest {

    @Test
    void masksEmailAddressesAndPhoneNumbers() {
        assertThat(SafePromptLog.mask("Mail emma@example.com or call +44 7700 900123, please."))
                .isEqualTo("Mail [email] or call [phone], please.");
    }

    @Test
    void keepsDatesAndShortNumbers() {
        assertThat(SafePromptLog.mask("Book 22 December 2026 off, LR-1001.")).isEqualTo("Book 22 December 2026 off, LR-1001.");
        assertThat(SafePromptLog.mask("2026-12-22")).isEqualTo("2026-12-22");
    }

    @Test
    void shortensLongTextToOneLine() {
        String longText = "word ".repeat(100);
        assertThat(SafePromptLog.shorten(longText)).hasSize(121).endsWith("…").doesNotContain("\n");
    }
}
