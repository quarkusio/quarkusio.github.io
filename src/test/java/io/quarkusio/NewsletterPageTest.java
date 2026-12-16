package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkusio.htmltest.HtmlPage;
import io.quarkusio.htmltest.Response;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class NewsletterPageTest extends HtmlTest {

    @Test
    void newsletterIndexHasSubstantialEditions() {
        HtmlPage page = visit("/newsletter/");
        int rowCount = page.locator(".newsletter-table tbody tr").count();
        assertTrue(rowCount >= 20,
                "Expected at least 20 newsletter rows but found " + rowCount);
    }

    @Test
    void newsletterEditionsLinkToValidPaths() {
        HtmlPage page = visit("/newsletter/");
        int linkCount = page.locator(".newsletter-table a[href^='/newsletter/']").count();
        assertTrue(linkCount >= 10,
                "Expected at least 10 newsletter links but found " + linkCount);
    }

    @Test
    void newsletterEditionShowsTitle() {
        HtmlPage page = visit("/newsletter/");
        int titleCount = page.locator(".newsletter-table .newsletter-title-col").count();
        assertTrue(titleCount >= 20,
                "Expected newsletter edition titles but found " + titleCount);
    }

    @Test
    void newsletterEditionsHaveSummaries() {
        HtmlPage page = visit("/newsletter/");
        int summaryCount = page.locator(".newsletter-table .newsletter-summary-col").count();
        assertTrue(summaryCount >= 20,
                "Expected newsletter edition summaries but found " + summaryCount);
    }

    @Test
    void newsletterEditionPageLoadsSuccessfully() {
        Response response = navigate("/newsletter/69/");
        assertEquals(200, response.status(),
                "Expected HTTP 200 for /newsletter/69/ but got " + response.status());
    }

    @Test
    void newsletterEditionPageHasTitle() {
        HtmlPage page = visit("/newsletter/69/");
        String title = page.title();
        assertNotNull(title, "Expected page to have a title");
        assertTrue(title.toLowerCase().contains("newsletter"),
                "Expected page title to contain 'newsletter' but was: " + title);
    }

    @Test
    void newsletterEditionPageHasContent() {
        HtmlPage page = visit("/newsletter/69/");
        String bodyText = page.locator("body").textContent();
        assertTrue(bodyText.length() > 500,
                "Expected newsletter edition page to have substantial content but body was only " + bodyText.length() + " chars");
    }

    @Test
    void olderNewsletterEditionPageLoads() {
        Response response = navigate("/newsletter/38/");
        assertEquals(200, response.status(),
                "Expected HTTP 200 for /newsletter/38/ but got " + response.status());
        String bodyText = response.page().locator("body").textContent();
        assertTrue(bodyText.length() > 500,
                "Expected older newsletter edition to have substantial content");
    }

    @Test
    void newsletterWithBibqueryRendersPublicationCards() {
        HtmlPage page = visit("/blog/quarkus-newsletter-13/");
        int cardCount = page.locator(".card").count();
        assertTrue(cardCount >= 10,
                "Expected at least 10 publication cards from where_exp filtering but found " + cardCount);
    }

    @Test
    void recentBlogNewsletterPostLoadsSuccessfully() {
        Response response = navigate("/blog/quarkus-newsletter-68/");
        assertEquals(200, response.status(),
                "Expected HTTP 200 for /blog/quarkus-newsletter-68/ but got " + response.status());
    }

    @Test
    void recentBlogNewsletterPostHasContent() {
        HtmlPage page = visit("/blog/quarkus-newsletter-68/");
        String bodyText = page.locator(".doc-content").first().textContent();
        assertTrue(bodyText.length() > 200,
                "Expected blog newsletter post to have substantial content but found only " + bodyText.length() + " chars");
    }

    @Test
    void recentBlogNewsletterPostHasNewsletterTitle() {
        HtmlPage page = visit("/blog/quarkus-newsletter-68/");
        String title = page.title();
        assertTrue(title.contains("Newsletter"),
                "Expected blog post title to contain 'Newsletter' but was: " + title);
    }
}
