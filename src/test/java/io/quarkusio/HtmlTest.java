package io.quarkusio;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkusio.htmltest.HtmlPage;
import io.quarkusio.htmltest.Response;

/**
 * Base for tests that read server-rendered pages from the live app without a browser. Tests
 * that need JavaScript to run extend {@link BrowserTest}, which builds on this.
 */
public abstract class HtmlTest {

    @TestHTTPResource
    protected String siteUrl;

    /** The root of the running site, without a trailing slash, so a path starting with "/" can be appended. */
    protected String siteBaseUrl() {
        // the injected URL ends with a slash, and the server rejects "//"
        return siteUrl.endsWith("/") ? siteUrl.substring(0, siteUrl.length() - 1) : siteUrl;
    }

    /** Gets a path of the running site and returns the response, e.g. {@code navigate("/guides/").status()}. */
    protected Response navigate(String path) {
        return Response.get(siteBaseUrl() + path);
    }

    /** Gets a path of the running site and parses it as HTML, e.g. {@code visit("/guides/")}. */
    protected HtmlPage visit(String path) {
        return navigate(path).page();
    }
}
