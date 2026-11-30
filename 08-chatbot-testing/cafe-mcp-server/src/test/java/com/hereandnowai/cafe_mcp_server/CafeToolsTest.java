package com.hereandnowai.cafe_mcp_server;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

// Plain JUnit tests for the café's rules: no Spring, no AI model, no network. They run in milliseconds.
// The clock is fixed to Saturday 28 November 2026, 10:00, so the answers never change.
class CafeToolsTest {

    Clock saturday = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneId.of("UTC"));
    CafeTools tools = new CafeTools(saturday);

    @Test
    void bookingTwoWeeksAheadIsSent() {
        assertThat(tools.requestLeave("Emma", "22 December"))
                .startsWith("Sent: leave request LR-1001 for Emma on Tuesday 22 December 2026");
    }

    @Test
    void tomorrowIsTooSoon() {
        assertThat(tools.requestLeave("Liam", "tomorrow"))
                .startsWith("Refused: Sunday 29 November 2026 is too soon")
                .contains("the earliest day you can ask for now is Saturday 12 December 2026");
    }

    @Test
    void theEarliestDayIsExactlyTwoWeeksAway() {
        assertThat(tools.requestLeave("Ava", "11 December")).startsWith("Refused:");
        assertThat(tools.requestLeave("Ava", "12 December")).startsWith("Sent:");
    }

    @Test
    void onlyTeamMembersCanAskForLeave() {
        // the model once filled in its own name: Java must say no
        assertThat(tools.requestLeave("Chai", "22 December"))
                .isEqualTo("Refused: 'Chai' is not on the Cloudberry Café team. Ask the person for their first name.");
        assertThat(tools.requestLeave(null, "22 December")).startsWith("Refused:");
    }

    @Test
    void askingTwiceMakesOnlyOneRequest() {
        tools.requestLeave("Emma", "22 December");
        assertThat(tools.requestLeave("Emma", "Tuesday, December 22nd"))
                .startsWith("Already sent: leave request LR-1001");
        assertThat(tools.requestLeave("Mia", "24 December")).startsWith("Sent: leave request LR-1002");
    }

    @Test
    void understandsTheWaysPeopleSayADay() {
        assertThat(tools.requestLeave("Emma", "next Friday")).contains("Friday 4 December 2026 is too soon");
        assertThat(tools.requestLeave("Noah", "2026-12-21")).contains("Monday 21 December 2026");
        assertThat(tools.requestLeave("Mia", "5 January")).contains("Tuesday 5 January 2027");   // no year: the next one
        assertThat(tools.requestLeave("Ethan", "next week")).startsWith("Refused: I don't understand the day");
    }

    @Test
    void rotaAndSpecials() {
        assertThat(tools.whoIsOnShift("Friday")).isEqualTo("Friday: opening shift: Liam and James; closing shift: Emma and Lucas");
        assertThat(tools.whoIsOnShift("22 December")).startsWith("Tuesday:");
        assertThat(tools.whoIsOnShift("someday")).startsWith("Unknown day");
        assertThat(tools.todaysSpecials()).isEqualTo("Specials on Saturday 28 November 2026: cloudberry pancakes and a maple flat white");
        assertThat(tools.currentDateTime()).isEqualTo("Saturday 28 November 2026, 10:00 (ISO date 2026-11-28)");
    }
}
