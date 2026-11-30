package com.hereandnowai.cafe_mcp_server;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

// The café's tools, now in their own app: an MCP server. Any MCP client (Chai, or another AI app) can list and call them.
// Same Java methods as in episode 5: only the package and the annotations changed (@Tool -> @McpTool, @ToolParam -> @McpToolParam).
// The model never runs code itself: it asks the client, the client calls this server, this server runs the method.
// Cloudberry Café is a made-up coffee shop; the rota and the specials are made up too.
@Component
public class CafeTools {

    private static final Logger log = LoggerFactory.getLogger(CafeTools.class);
    private static final DateTimeFormatter NICE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH);

    // This week's specials (they change every day of the week)
    private final Map<DayOfWeek, String> specials = Map.of(
            DayOfWeek.MONDAY, "cloudberry scone and a ginger oat latte",
            DayOfWeek.TUESDAY, "tomato soup with sourdough and a honey lavender latte",
            DayOfWeek.WEDNESDAY, "spinach quiche and an iced vanilla cold brew",
            DayOfWeek.THURSDAY, "banana bread and a cardamom cappuccino",
            DayOfWeek.FRIDAY, "cheese toastie and a hazelnut mocha",
            DayOfWeek.SATURDAY, "cloudberry pancakes and a maple flat white",
            DayOfWeek.SUNDAY, "apple crumble and a cinnamon hot chocolate");

    // The rota: who works the opening shift (6:30-14:30) and the closing shift (12:00-19:30)
    private final Map<DayOfWeek, String> rota = Map.of(
            DayOfWeek.MONDAY, "opening shift: Emma and Liam; closing shift: Sophia and Ethan",
            DayOfWeek.TUESDAY, "opening shift: Ava and Lucas; closing shift: Noah and Mia",
            DayOfWeek.WEDNESDAY, "opening shift: Emma and Ethan; closing shift: Liam and James",
            DayOfWeek.THURSDAY, "opening shift: Sophia and Mia; closing shift: Noah and Ava",
            DayOfWeek.FRIDAY, "opening shift: Liam and James; closing shift: Emma and Lucas",
            DayOfWeek.SATURDAY, "opening shift: Noah and Ava; closing shift: Sophia and Emma",
            DayOfWeek.SUNDAY, "opening shift: Mia and Ethan; closing shift: Lucas and James");

    // Who works at the café (a model may fill in any name, so Java checks it)
    private final Set<String> team = Set.of("Olivia", "Noah", "Sophia", "Lucas", "Emma", "Liam", "Ava", "Ethan", "Mia", "James");

    // Episode 8: the clock is a field, so a test can use a fixed date (Spring uses the real clock)
    private final Clock clock;

    public CafeTools() {
        this(Clock.systemDefaultZone());
    }

    CafeTools(Clock clock) {
        this.clock = clock;
    }

    // Leave requests sent so far (kept in memory: a restart empties the list)
    private final List<String> leaveRequests = new CopyOnWriteArrayList<>();

    // Tool 1: the model can't see a clock, so we lend it ours
    @McpTool(description = "Get the current date, day of the week and time at Cloudberry Café",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true))   // only reads: safe to call any time
    public String currentDateTime() {
        log.info("TOOL CALLED: currentDateTime()");
        LocalDateTime now = LocalDateTime.now(clock).withSecond(0).withNano(0);
        return now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH))
                + " (ISO date " + now.toLocalDate() + ")";
    }

    // Tool 2: live data that is in no document
    @McpTool(description = "Get today's specials at Cloudberry Café. The specials change every day.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true))   // only reads: safe to call any time
    public String todaysSpecials() {
        log.info("TOOL CALLED: todaysSpecials()");
        LocalDate today = LocalDate.now(clock);
        return "Specials on " + today.format(NICE) + ": " + specials.get(today.getDayOfWeek());
    }

    // Tool 3: look something up, with a parameter the model fills in
    @McpTool(description = "Find out who works the opening shift and the closing shift at Cloudberry Café on a given day",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true))   // only reads: safe to call any time
    public String whoIsOnShift(
            @McpToolParam(description = "today, tomorrow, a day of the week such as Monday, or a date such as 22 December") String day) {
        log.info("TOOL CALLED: whoIsOnShift(day={})", day);
        DayOfWeek dow = toDayOfWeek(day);
        if (dow == null) {
            return "Unknown day '" + day + "'. Use today, tomorrow, a day of the week such as Monday, or a date such as 22 December.";
        }
        return dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ": " + rota.get(dow);   // the rota repeats every week
    }

    // Tool 4: an ACTION. It changes something, so Java checks the rules, not the model
    @McpTool(description = "Book a day off: send a leave request for one day to Olivia, the café manager. "
            + "This tool checks the leave rules itself, so always call it; never decide the rules yourself.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false))   // changes something, deletes nothing
    public String requestLeave(
            @McpToolParam(description = "First name of the team member, for example Emma") String name,
            @McpToolParam(description = "The day off, as the person said it: tomorrow, next Friday, 22 December or 2026-12-22") String day) {
        log.info("TOOL CALLED: requestLeave(name={}, day={})", name, day);
        if (name == null || !team.contains(name.trim())) {            // 1. is it someone on the team?
            return "Refused: '" + name + "' is not on the Cloudberry Café team. Ask the person for their first name.";
        }
        LocalDate date = toDate(day);                                 // 2. is it a real day? (Java does the date maths)
        if (date == null) {
            return "Refused: I don't understand the day '" + day + "'. Say it like 22 December.";
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate earliest = today.plusWeeks(2);                      // 3. the handbook rule: ask 2 weeks before
        if (date.isBefore(earliest)) {
            return "Refused: " + date.format(NICE) + " is too soon. Leave must be requested at least 2 weeks before, "
                    + "so the earliest day you can ask for now is " + earliest.format(NICE) + ".";
        }
        for (String request : leaveRequests) {                        // 4. episode 7: asked twice? (agents repeat steps)
            if (request.endsWith(" " + name.trim() + " " + date)) {
                return "Already sent: leave request " + request.substring(0, 7) + " for " + name.trim() + " on "
                        + date.format(NICE) + ". No new request was made.";
            }
        }
        String id = "LR-" + (1001 + leaveRequests.size());            // 5. all good: send the request
        leaveRequests.add(id + " " + name.trim() + " " + date);
        return "Sent: leave request " + id + " for " + name.trim() + " on " + date.format(NICE)
                + ". Olivia, the café manager, will approve or decline it in the BerryRota app.";
    }

    // "tomorrow", "next Friday", "22 December", "Tuesday, December 22nd" or "2026-12-22" -> a date
    private LocalDate toDate(String day) {
        if (day == null) return null;
        String d = day.trim().toLowerCase(Locale.ENGLISH).replace(",", "")
                .replaceAll("(\\d)(st|nd|rd|th)", "$1")                  // 22nd -> 22
                .replaceAll("^(monday|tuesday|wednesday|thursday|friday|saturday|sunday) ", "");   // drop the weekday
        LocalDate today = LocalDate.now(clock);
        if (d.equals("today")) return today;
        if (d.equals("tomorrow")) return today.plusDays(1);
        for (DayOfWeek dow : DayOfWeek.values()) {                      // "friday" or "next friday": the next one to come
            String name = dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ENGLISH);
            if (d.equals(name) || d.equals("next " + name) || d.equals("this " + name)) {
                return today.with(TemporalAdjusters.next(dow));
            }
        }
        for (String pattern : List.of("yyyy-MM-dd", "d MMMM yyyy", "MMMM d yyyy")) {   // with a year
            try {
                return LocalDate.parse(d, formatter(pattern));
            } catch (DateTimeParseException e) {
                // try the next pattern
            }
        }
        for (String pattern : List.of("d MMMM", "MMMM d", "d MMM", "MMM d")) {          // without a year
            try {
                LocalDate date = MonthDay.parse(d, formatter(pattern)).atYear(today.getYear());
                return date.isBefore(today) ? date.plusYears(1) : date;   // the next one to come
            } catch (DateTimeParseException e) {
                // try the next pattern
            }
        }
        return null;
    }

    private DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
    }

    private DayOfWeek toDayOfWeek(String day) {
        if (day == null) return null;
        String d = day.trim().toLowerCase(Locale.ENGLISH);
        if (d.equals("today")) return LocalDate.now(clock).getDayOfWeek();
        if (d.equals("tomorrow")) return LocalDate.now(clock).plusDays(1).getDayOfWeek();
        for (DayOfWeek dow : DayOfWeek.values()) {
            if (d.startsWith(dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ENGLISH))) {
                return dow;
            }
        }
        LocalDate date = toDate(day);                              // also accept a date like 22 December
        return date == null ? null : date.getDayOfWeek();
    }
}
