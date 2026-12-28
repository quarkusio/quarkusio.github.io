package io.quarkusio;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import java.io.StringReader;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An AsciiDoc {@code include::} that cannot be resolved only logs a warning and renders an empty code block, so
 * a broken include is invisible unless something looks for it. This crawls every blog post in the sitemap and
 * fails on any {@code <pre>} with no content.
 */
@QuarkusTest
public class EmptyCodeBlockTest {

    // <pre ...> (optionally wrapping <code ...>) with nothing but whitespace inside
    private static final Pattern EMPTY_PRE = Pattern.compile(
            "<pre\\b[^>]*>\\s*(<code\\b[^>]*>\\s*</code>\\s*)?</pre>", Pattern.CASE_INSENSITIVE);

    @TestHTTPResource
    URL siteUrl;

    @Test
    void blogPostsHaveNoEmptyCodeBlocks() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            List<String> paths = blogPaths(client);
            assertTrue(paths.size() > 50, "Expected to find many blog posts in the sitemap but found " + paths.size());

            List<String> problems = new ArrayList<>();
            for (String path : paths) {
                HttpResponse<String> response = client.send(
                        HttpRequest.newBuilder().uri(URI.create(siteUrl.toString().replaceAll("/$", "") + path)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && EMPTY_PRE.matcher(response.body()).find()) {
                    problems.add(path);
                }
            }
            assertTrue(problems.isEmpty(),
                    "These blog posts contain an empty code block (check for an unresolved include::): " + problems);
        }
    }

    private List<String> blogPaths(HttpClient client) throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(siteUrl.toString().replaceAll("/$", "") + "/sitemap.xml")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), "Expected 200 for /sitemap.xml");
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        NodeList locs = factory.newDocumentBuilder().parse(new InputSource(new StringReader(response.body())))
                .getElementsByTagNameNS("http://www.sitemaps.org/schemas/sitemap/0.9", "loc");
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < locs.getLength(); i++) {
            String path = URI.create(locs.item(i).getTextContent().trim()).getPath();
            if (path.startsWith("/blog/") && path.length() > "/blog/".length() && !path.matches("/blog/page\\d+/?")) {
                paths.add(path);
            }
        }
        return paths;
    }
}
