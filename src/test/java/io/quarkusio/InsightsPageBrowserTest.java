package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class InsightsPageBrowserTest extends BrowserTest {

    @Test
    void upcomingSessionTimeIsConvertedToLocalTime() {
        page.navigate(baseUrl + "/insights/");

        // time.js fills the empty #convertedTime element from its data-utc attribute
        Locator convertedTime = page.locator("#convertedTime");
        assertTrue(convertedTime.isVisible(), "Expected #convertedTime to be visible");

        String text = convertedTime.innerText();
        assertTrue(text.startsWith("Date & Time: "),
                "Expected #convertedTime to be filled in with the local time, but was: '" + text + "'");
        assertFalse(text.contains("Invalid Date"),
                "Expected data-utc to be a parseable date, but #convertedTime showed: '" + text + "'");
    }
}
