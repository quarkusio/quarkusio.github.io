package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class InsightsPageTest extends BrowserTest {

    @Test
    void insightsPageHasUpcomingSession() {
        page.navigate(baseUrl + "/insights/",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));

        var convertedTime = page.locator("#convertedTime");
        assertTrue(convertedTime.isVisible(), "Expected #convertedTime to be visible");

        String dataUtc = convertedTime.getAttribute("data-utc");
        assertNotNull(dataUtc, "Expected data-utc attribute on #convertedTime");
        assertFalse(dataUtc.isEmpty(), "Expected non-empty data-utc attribute on #convertedTime");
    }

    @Test
    void insightsPageHasScheduledSessions() {
        page.navigate(baseUrl + "/insights/",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));

        var scheduledTitles = page.locator(".card-static .title");
        int count = scheduledTitles.count();
        assertTrue(count >= 1, "Expected at least 1 scheduled session, but found " + count);

        String firstScheduled = scheduledTitles.first().innerText();
        // Only sessions with an episode number get the "Episode #n: " prefix; others, such as a winter break
        // notice, are shown with just their title
        assertFalse(firstScheduled.isBlank(), "Expected the first scheduled title to be non-empty");
        assertFalse(firstScheduled.startsWith("Episode") && !firstScheduled.matches("(?s)Episode #\\d+: .+"),
                "Expected an episode title to look like 'Episode #<number>: <title>', but was: " + firstScheduled);
        assertFalse(firstScheduled.contains("{"), "Expected the title to be fully interpolated, but was: " + firstScheduled);
    }

    @Test
    void insightsPageHasArchivedEpisodesTable() {
        page.navigate(baseUrl + "/insights/",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));

        var table = page.locator("table.tableblock");
        assertTrue(table.isVisible(), "Expected archived episodes table to be visible");

        var headers = table.locator("thead th");
        assertEquals(5, headers.count(), "Expected 5 table headers");
        assertEquals("Episode", headers.nth(0).innerText().trim());
        assertEquals("Title", headers.nth(1).innerText().trim());
        assertEquals("Guest(s)", headers.nth(2).innerText().trim());
        assertEquals("Streaming Date", headers.nth(3).innerText().trim());
        assertEquals("Links", headers.nth(4).innerText().trim());

        var rows = table.locator("tbody tr");
        assertTrue(rows.count() >= 1, "Expected at least 1 row in archived episodes table");

        var firstRowEpisode = rows.first().locator("td").first().innerText().trim();
        assertFalse(firstRowEpisode.isEmpty(), "Expected first row episode to be non-empty");
    }
}
