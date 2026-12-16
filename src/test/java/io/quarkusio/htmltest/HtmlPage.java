package io.quarkusio.htmltest;


import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * A server-rendered page, fetched over plain HTTP and parsed with jsoup, which tests can query without a browser.
 * <p>
 * This is deliberately small and shaped like the part of Playwright's {@code Page} that static-page tests use, so
 * that a test can move between the two. It sees only the HTML the server sends: nothing runs JavaScript, so
 * anything a script adds, removes or hides is invisible here. Tests of that behaviour still need a browser.
 * <p>
 * Practice for https://github.com/quarkusio/quarkus/issues/59214, so the surface is meant to be easy to lift out
 * into a library. It is not specific to this site.
 */
public final class HtmlPage {

    private final Response response;
    private final Document document;

    HtmlPage(Response response) {
        this.response = response;
        this.document = Jsoup.parse(response.text(), response.url());
    }

    /** The response this page was parsed from, for its status and headers. */
    public Response response() {
        return response;
    }

    /** The URL the content came from, after any redirects. */
    public String url() {
        return response.url();
    }

    public String title() {
        return document.title();
    }

    /**
     * The page's HTML, serialized from the parsed document, like Playwright's {@code Page.content()}. Parsing
     * normalizes the markup (entities, whitespace, implied tags), so for the bytes exactly as served, use
     * {@code response().text()}.
     */
    public String content() {
        return document.outerHtml();
    }

    /** Every element matching a CSS selector. */
    public Matches locator(String cssSelector) {
        return new Matches(document.select(cssSelector), cssSelector);
    }

    public Document document() {
        return document;
    }
}
