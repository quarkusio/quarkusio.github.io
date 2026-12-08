package io.quarkus.website.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.SimpleFileServer;
import com.sun.net.httpserver.SimpleFileServer.OutputLevel;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/**
 * A site served under a root path (a GitHub Pages project site, for example) needs the theme's own assets
 * to follow the root path, and not point at the server root.
 * <p>
 * The generated site is served from a {@code foo} directory, the way such a site is deployed, and every asset
 * the page references is fetched.
 */
@QuarkusTest
@RoqAndRoll(port = 8083)
@TestProfile(ThemeRootPathTest.RootPathProfile.class)
class ThemeRootPathTest {

    private static final Pattern URL_ATTRIBUTE = Pattern.compile("(?:(?:src|href)=\"|url\\(')(/[^\"')]*)");

    public static class RootPathProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("quarkus.http.root-path", "/foo");
        }
    }

    private Path deployment;
    private HttpServer server;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void serveUnderRootPath() throws IOException {
        deployment = Files.createTempDirectory("theme-root-path");
        // A copy, because the file server does not follow symbolic links
        Path site = ThemeSite.outputDir().toAbsolutePath();
        try (Stream<Path> files = Files.walk(site)) {
            for (Path source : (Iterable<Path>) files::iterator) {
                Path target = deployment.resolve("foo").resolve(site.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(source, target);
                }
            }
        }
        server = SimpleFileServer.createFileServer(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0),
                deployment, OutputLevel.NONE);
        server.start();
    }

    @AfterEach
    void stop() throws IOException {
        server.stop(0);
        try (Stream<Path> files = Files.walk(deployment)) {
            for (Path p : (Iterable<Path>) files.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
        }
    }

    @Test
    void everyRootRelativeUrlOnThePageResolvesUnderTheRootPath() throws Exception {
        Set<String> urls = rootRelativeUrls();
        assertFalse(urls.isEmpty(), "the page should reference some root-relative URLs");
        for (String url : urls) {
            assertTrue(url.equals("/foo") || url.startsWith("/foo/"), "URL without the root path: " + url);
            assertEquals(200, status(url), "GET " + url);
        }
    }

    @Test
    void themeAssetsAreReferenced() {
        String html = ThemeSite.indexHtml();
        for (String url : new String[] {
                "src=\"/foo/assets/javascript/colormode.js\"",
                "src=\"/foo/assets/javascript/mobile-nav.js\"",
                "src=\"/foo/assets/images/quarkus_logo_horizontal_rgb_600px_reverse.webp\"",
                "src=\"/foo/assets/images/quarkus_logo_horizontal_rgb_reverse.svg\"",
                // Links to quarkus.io, not the site root, like the header logo
                "<a href=\"https://quarkus.io/\"><img loading=\"lazy\"" }) {
            assertTrue(html.contains(url), "expected " + url + " in the page");
        }
    }

    @Test
    void theServerRootDoesNotServeTheAssets() throws Exception {
        // Guards the test itself: an unprefixed URL would 404 on such a deployment
        assertEquals(404, status("/assets/javascript/colormode.js"));
    }

    private Set<String> rootRelativeUrls() {
        Set<String> urls = new TreeSet<>();
        Matcher m = URL_ATTRIBUTE.matcher(ThemeSite.indexHtml());
        while (m.find()) {
            urls.add(m.group(1));
        }
        return urls;
    }

    private int status(String path) throws Exception {
        URI uri = URI.create("http://localhost:" + server.getAddress().getPort() + path);
        return client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
