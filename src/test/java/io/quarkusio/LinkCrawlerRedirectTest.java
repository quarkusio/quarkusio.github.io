package io.quarkusio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Yes, this is tests for the tests. We've reached that level.
 * But writing a Link Crawler is hard.
 * The parts of {@link LinkCrawler} that recognise redirect stubs, which can be
 * checked without a browser.
 */
class LinkCrawlerRedirectTest {

    @Test
    void refreshUrlReadsTheTargetOfAMetaRefresh() {
        // as written by templates/layouts/redirect.html
        assertEquals("https://quarkiverse.github.io/quarkiverse-docs/quarkus-amazon-services/dev/amazon-kms.html",
                LinkCrawler.refreshUrl("0; url=https://quarkiverse.github.io/quarkiverse-docs/quarkus-amazon-services/dev/amazon-kms.html"));
        assertEquals("/guides/aws-lambda", LinkCrawler.refreshUrl("0; url=/guides/aws-lambda"));
    }

    @Test
    void refreshUrlAcceptsTheOtherSpellings() {
        assertEquals("/a", LinkCrawler.refreshUrl("0;URL=/a"));
        assertEquals("/a", LinkCrawler.refreshUrl(" 5 , url = '/a' "));
        assertEquals("/a b", LinkCrawler.refreshUrl("0; url=\"/a b\""));
    }

    @Test
    void refreshUrlIsNullWithoutATarget() {
        assertNull(LinkCrawler.refreshUrl(null));
        // a refresh without a url reloads the page itself, so it is not a redirect
        assertNull(LinkCrawler.refreshUrl("30"));
        assertNull(LinkCrawler.refreshUrl(""));
    }

    @Test
    void sameDocumentIgnoresTheFragmentAndTrailingSlash() {
        assertTrue(LinkCrawler.sameDocument("http://localhost:8082/guides/x/", "http://localhost:8082/guides/x"));
        assertTrue(LinkCrawler.sameDocument("http://localhost:8082/guides/x/#section", "http://localhost:8082/guides/x/"));
        assertFalse(LinkCrawler.sameDocument("https://quarkiverse.github.io/quarkiverse-docs/x/dev/",
                "http://localhost:8082/guides/x/"));
        assertFalse(LinkCrawler.sameDocument(null, "http://localhost:8082/"));
    }
}
