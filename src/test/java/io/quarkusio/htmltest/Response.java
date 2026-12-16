package io.quarkusio.htmltest;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a server answered: the status, headers and body, shaped like Playwright's {@code Response}. {@link #page()}
 * parses the body as HTML.
 * <p>
 * Practice for https://github.com/quarkusio/quarkus/issues/59214.
 */
public final class Response {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final HttpResponse<String> response;
    private HtmlPage page;

    private Response(HttpResponse<String> response) {
        this.response = response;
    }

    /** Gets {@code url}, following redirects, and returns whatever comes back, whatever the status. */
    public static Response get(String url) {
        try {
            return new Response(CLIENT.send(
                    HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET().build(),
                    HttpResponse.BodyHandlers.ofString()));
        } catch (IOException e) {
            throw new IllegalStateException("Could not fetch " + url, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted fetching " + url, e);
        }
    }

    /** The URL the content came from, after any redirects. */
    public String url() {
        return response.uri().toString();
    }

    public int status() {
        return response.statusCode();
    }

    /** True for a 2xx status. */
    public boolean ok() {
        return status() >= 200 && status() < 300;
    }

    /** The response headers, with lower-case names, like Playwright's. */
    public Map<String, List<String>> headers() {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        response.headers().map().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
        return headers;
    }

    /** The body, as served. */
    public String text() {
        return response.body();
    }

    /** The body parsed as HTML. */
    public HtmlPage page() {
        if (page == null) {
            page = new HtmlPage(this);
        }
        return page;
    }
}
