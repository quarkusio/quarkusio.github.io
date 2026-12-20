package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class RssFeedTest extends BrowserTest {

    @Override
    @BeforeEach
    void createContext() {
    }

    @Override
    @AfterEach
    void closeContext() {
    }

    private String fetchFeed() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/feed.xml"))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(),
                "Expected 200 for /feed.xml but got " + response.statusCode());
        String body = response.body();
        assertFalse(body.isEmpty(), "Feed response body should not be empty");
        return body;
    }

    private Document parseFeed(String body) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setAttribute("jdk.xml.maxGeneralEntitySizeLimit", 0);
        factory.setAttribute("jdk.xml.totalEntitySizeLimit", 0);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(body)));
    }

    @Test
    void feedIsValidXml() throws Exception {
        String body = fetchFeed();
        try {
            parseFeed(body);
        } catch (Exception e) {
            fail("Feed XML is not valid: " + e.getMessage());
        }
    }

    @Test
    void feedContainsEnoughPosts() throws Exception {
        Document doc = parseFeed(fetchFeed());

        int itemCount = doc.getElementsByTagName("item").getLength();
        int entryCount = doc.getElementsByTagName("entry").getLength();
        int feedCount = Math.max(itemCount, entryCount);

        assertTrue(feedCount >= 400,
                "Feed should contain at least 400 posts (issue #2421), but only has " + feedCount);
    }

    @Test
    void feedDescriptionsAreEscaped() throws Exception {
        Document doc = parseFeed(fetchFeed());
        NodeList descriptions = doc.getElementsByTagName("description");

        assertTrue(descriptions.getLength() > 0, "Feed should have description elements");

        for (int i = 0; i < descriptions.getLength(); i++) {
            Element desc = (Element) descriptions.item(i);
            NodeList children = desc.getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                Node child = children.item(j);
                assertNotEquals(Node.ELEMENT_NODE, child.getNodeType(),
                        "Description #" + i + " contains unescaped HTML element <" + child.getNodeName()
                                + ">. HTML in descriptions must be entity-escaped.");
            }
        }
    }

    // src, href and poster attributes of start tags; escaped markup in code samples is text, so it is not matched
    private static final Pattern URL_ATTRIBUTE = Pattern.compile(
            "<[a-zA-Z][^<>]*?\\s(?:src|href|poster)\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    // URLs that do not depend on where the content is shown
    private static final Pattern NEEDS_NO_BASE = Pattern.compile("^(?:https?:|mailto:|tel:|data:|#)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSIONED_PATH = Pattern.compile("^/version/([^/]+)/");

    /**
     * Feed readers show a post away from its page, and RSS has no way to say what relative URLs are relative to,
     * so every link and image in the feed must be absolute. The ones on this site must also exist.
     */
    @Test
    void feedLinksAreAbsoluteAndResolve() throws Exception {
        Document doc = parseFeed(fetchFeed());
        NodeList items = doc.getElementsByTagName("item");
        assertTrue(items.getLength() > 0, "Feed should have items");

        List<String> relative = new ArrayList<>();
        Map<String, String> localUrls = new TreeMap<>(); // local URL -> the post it is in
        int urlCount = 0;
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String post = item.getElementsByTagName("link").item(0).getTextContent().strip();
            Matcher m = URL_ATTRIBUTE.matcher(item.getElementsByTagName("description").item(0).getTextContent());
            while (m.find()) {
                urlCount++;
                String url = m.group(1).replace("&amp;", "&");
                if (!NEEDS_NO_BASE.matcher(url).find()) {
                    relative.add(url + " (in " + post + ")");
                    continue;
                }
                if (LinkCrawler.isDoNotVisit(url)) {
                    continue;
                }
                String local = LinkCrawler.toLocalUrl(siteUrl(), url);
                if (local != null) {
                    localUrls.putIfAbsent(stripFragment(local), post);
                }
            }
        }
        assertTrue(urlCount > 0, "Feed should contain links and images");
        assertTrue(relative.isEmpty(), relative.size() + " relative URL(s) in the feed, which readers resolve"
                + " against the feed URL or not at all:\n  " + String.join("\n  ", relative));

        List<String> broken = checkLocalUrls(localUrls);
        assertTrue(broken.isEmpty(), broken.size() + " link(s) or image(s) in the feed do not resolve:\n  "
                + String.join("\n  ", broken));
    }

    private List<String> checkLocalUrls(Map<String, String> localUrls) throws Exception {
        Map<String, Boolean> builtVersions = new ConcurrentHashMap<>();
        List<String> broken = Collections.synchronizedList(new ArrayList<>());
        try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
                ExecutorService executor = Executors.newFixedThreadPool(16)) {
            List<Future<?>> checks = new ArrayList<>();
            for (Map.Entry<String, String> entry : localUrls.entrySet()) {
                checks.add(executor.submit(() -> {
                    String url = entry.getKey();
                    String path = url.substring(siteUrl().length());
                    String trimmed = path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
                    if (LinkCrawler.isKnownBrokenPath(trimmed)) {
                        return null;
                    }
                    int status = status(client, url);
                    if (status < 400) {
                        return null;
                    }
                    // Guides of older versions are not generated by every build (e.g. the only-latest-guides profile)
                    Matcher version = VERSIONED_PATH.matcher(path);
                    if (version.find() && !builtVersions.computeIfAbsent(version.group(1),
                            v -> status(client, siteUrl() + "/version/" + v + "/guides/") < 400)) {
                        return null;
                    }
                    broken.add(status + " " + path + " (in " + entry.getValue() + ")");
                    return null;
                }));
            }
            for (Future<?> check : checks) {
                check.get();
            }
        }
        Collections.sort(broken);
        return broken;
    }

    private static int status(HttpClient client, String url) {
        Exception last = null;
        for (int attempt = 1; attempt <= STATUS_ATTEMPTS; attempt++) {
            try {
                return client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build(),
                        HttpResponse.BodyHandlers.discarding()).statusCode();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return 599;
            } catch (Exception e) {
                last = e;
                try {
                    Thread.sleep(500L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        System.err.println("No response from " + url + " after " + STATUS_ATTEMPTS + " attempts: " + last);
        return 599;
    }

    private static final int STATUS_ATTEMPTS = 3;

    private static String stripFragment(String url) {
        int hash = url.indexOf('#');
        return hash < 0 ? url : url.substring(0, hash);
    }

    private String siteUrl() {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Test
    void feedTitlesDoNotContainHtmlTags() throws Exception {
        Document doc = parseFeed(fetchFeed());
        NodeList titles = doc.getElementsByTagName("title");

        assertTrue(titles.getLength() > 0, "Feed should have title elements");

        for (int i = 0; i < titles.getLength(); i++) {
            String title = titles.item(i).getTextContent();
            String rawHtml = UnrenderedMarkupDetector.findRawHtmlTag(title);
            assertNull(rawHtml, "Title #" + i + " \"" + title + "\" contains raw HTML: " + rawHtml);
        }
    }

    @Test
    void feedTitlesDoNotContainUnrenderedMarkup() throws Exception {
        Document doc = parseFeed(fetchFeed());
        NodeList titles = doc.getElementsByTagName("title");

        for (int i = 0; i < titles.getLength(); i++) {
            String title = titles.item(i).getTextContent();
            List<String> findings = UnrenderedMarkupDetector.findUnrenderedMarkup(title);
            assertTrue(findings.isEmpty(),
                    "Title #" + i + " \"" + title + "\" contains unrendered markup: "
                            + String.join("; ", findings));
        }
    }
}
