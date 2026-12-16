package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkusio.htmltest.HtmlPage;
import io.quarkusio.htmltest.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.quarkusio.UnrenderedMarkupDetector.assertDoesNotContainRawHtml;
import static io.quarkusio.UnrenderedMarkupDetector.assertDoesNotContainUnrenderedMarkup;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Renders the critical pages in a browser against the live app. The files the generator
 * writes are checked by {@link SmokePageTest}.
 */
@QuarkusTest
public class CorePageSenseTest extends HtmlTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "/",
            "/about/",
            "/blog/",
            "/guides/",
            "/get-started/",
            "/support/",
            "/newsletter/",
            "/community/",
            "/events/",
            "/userstories/",
            "/releases/",
            "/eol/",
            "/security/"
    })
    void criticalPageReturns200(String path) {
        Response response = navigate(path);
        assertEquals(200, response.status(),
                "Expected 200 for " + path + " but got " + response.status());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/",
            "/about/",
            "/blog/",
            "/guides/",
            "/get-started/",
            "/support/"
    })
    void criticalPageHasValidTitle(String path) {
        HtmlPage page = visit(path);
        String title = page.title();
        assertFalse(title == null || title.isBlank(),
                "Page title should not be null or empty for " + path);
        String lowerTitle = title.toLowerCase();
        assertFalse(lowerTitle.contains("undefined"),
                "Page title should not contain 'undefined' for " + path + ", got: " + title);
        assertFalse(lowerTitle.contains("null"),
                "Page title should not contain 'null' for " + path + ", got: " + title);
        assertFalse(lowerTitle.contains("error"),
                "Page title should not contain 'error' for " + path + ", got: " + title);
        assertFalse(lowerTitle.contains("exception"),
                "Page title should not contain 'Exception' for " + path + ", got: " + title);
    }

    @Test
    void homepageDoesNotContainUnrenderedMarkup() {
        HtmlPage page = visit("/");
        assertDoesNotContainUnrenderedMarkup(page, "Homepage");
    }

    @Test
    void homepageDoesNotContainRawHtmlTags() {
        HtmlPage page = visit("/");
        assertDoesNotContainRawHtml(page, "Homepage");
    }
}
