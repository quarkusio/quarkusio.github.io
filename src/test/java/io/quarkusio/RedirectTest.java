package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.eclipse.microprofile.config.ConfigProvider;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class RedirectTest extends BrowserTest {

    private static final Pattern META_REFRESH = Pattern.compile(
            "<meta\\s+http-equiv=['\"]refresh['\"]\\s+content=['\"]0;\\s*url='?([^'\"]+)'?['\"]",
            Pattern.CASE_INSENSITIVE);

    @Override
    @BeforeEach
    void createContext() {
    }

    @Override
    @AfterEach
    void closeContext() {
    }

    private String getMetaRefreshUrl(String path) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        String html = response.body();
        Matcher m = META_REFRESH.matcher(html);
        assertTrue(m.find(), "Expected a meta refresh tag on " + path + " but page content was: " + html);
        return m.group(1);
    }

    @Test
    void continuumRedirectsToVersatility() throws Exception {
        String target = getMetaRefreshUrl("/continuum/");
        assertTrue(target.contains("/versatility"),
                "Expected /continuum/ to redirect to /versatility/ but target is: " + target);
    }

    @Test
    void communityRedirectsToGitHubDiscussions() throws Exception {
        String target = getMetaRefreshUrl("/community/");
        assertTrue(target.contains("github.com/quarkusio/quarkus/discussions"),
                "Expected /community/ to redirect to GitHub Discussions but target is: " + target);
    }

    @Test
    void publicationsRedirectsToNewsletter() throws Exception {
        String target = getMetaRefreshUrl("/publications/");
        assertTrue(target.contains("/newsletter"),
                "Expected /publications/ to redirect to /newsletter/ but target is: " + target);
    }

    @Test
    void migrateToQuarkusRedirectsToSpringMigrate() throws Exception {
        String target = getMetaRefreshUrl("/migrate-to-quarkus/");
        assertTrue(target.contains("/spring/migrate"),
                "Expected /migrate-to-quarkus/ to redirect to /spring/migrate but target is: " + target);
    }

    @Test
    void githubRedirectsToQuarkusRepo() throws Exception {
        String target = getMetaRefreshUrl("/github/");
        assertTrue(target.contains("github.com/quarkusio/quarkus"),
                "Expected /github/ to redirect to GitHub repo but target is: " + target);
    }

    // Renamed guides keep redirects from their old names, because extension metadata
    // in released Quarkus versions and external pages still link to the old names.
    @ParameterizedTest
    @CsvSource({
            "/guides/hibernate-search-elasticsearch/, /guides/hibernate-search-orm-elasticsearch",
            "/guides/kafka-reactive-getting-started/, /guides/kafka-getting-started",
            "/guides/rest-client-multipart/, /guides/resteasy-client-multipart",
            "/guides/rest-client-reactive/, /guides/rest-client",
            "/guides/resteasy-reactive/, /guides/rest",
            "/guides/resteasy-reactive-migration/, /guides/rest-migration",
            "/guides/resteasy-reactive-virtual-threads/, /guides/rest-virtual-threads",
            "/guides/security-architecture-concept/, /guides/security-architecture",
            "/guides/security-authentication-mechanisms-concept/, /guides/security-authentication-mechanisms",
            "/guides/security-authorization-of-web-endpoints-reference/, /guides/security-authorize-web-endpoints-reference",
            "/guides/security-basic-authentication-concept/, /guides/security-basic-authentication",
            "/guides/security-identity-providers-concept/, /guides/security-identity-providers",
            "/guides/security-jpa-concept/, /guides/security-jpa",
            "/guides/security-oidc-bearer-token-authentication-concept/, /guides/security-oidc-bearer-token-authentication",
            "/guides/security-oidc-code-flow-authentication-concept/, /guides/security-oidc-code-flow-authentication",
            "/guides/security-openid-connect/, /guides/security-oidc-bearer-token-authentication-tutorial",
            "/guides/security-openid-connect-web-authentication/, /guides/security-oidc-code-flow-authentication-concept",
            "/guides/security-overview-concept/, /guides/security-overview",
            "/guides/security-proactive-authentication-concept/, /guides/security-proactive-authentication",
            "/guides/security-vulnerability-detection-concept/, /guides/security-vulnerability-detection",
            "/guides/security-webauthn-concept/, /guides/security-webauthn",
            "/guides/update-to-quarkus-3/, /guides/update-quarkus"
    })
    void renamedGuidesRedirectToTheirNewNames(String oldPath, String newPath) throws Exception {
        String target = getMetaRefreshUrl(oldPath);
        assertTrue(target.endsWith(newPath),
                "Expected " + oldPath + " to redirect to " + newPath + " but target is: " + target);
    }

    private static final Path REDIRECTS = Path.of("content/redirects");
    private static final Pattern NEW_URL = Pattern.compile("^newUrl:\\s*['\"]?([^'\"\\s]+)['\"]?\\s*$", Pattern.MULTILINE);
    private static final int MAX_HOPS = 5;

    // The redirect files whose target is on this site; the others go to other sites, which
    // the tests do not depend on
    static Stream<Arguments> redirectsToThisSite() throws IOException {
        try (Stream<Path> files = Files.walk(REDIRECTS)) {
            List<Arguments> redirects = new ArrayList<>();
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                Matcher m = NEW_URL.matcher(Files.readString(file));
                if (m.find() && m.group(1).startsWith("/")) {
                    redirects.add(Arguments.of(REDIRECTS.relativize(file).toString(), m.group(1)));
                }
            }
            return redirects.stream();
        }
    }

    // A redirect to a page that is gone only shows up in the link crawler if some page links
    // to the redirect, and then only on the slow crawl, so every redirect is checked here
    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("redirectsToThisSite")
    void redirectsToThisSiteLeadToAPage(String file, String newUrl) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        String path = newUrl;
        List<String> visited = new ArrayList<>();
        for (int hop = 0; hop < MAX_HOPS; hop++) {
            visited.add(path);
            int hash = path.indexOf('#');
            String withoutFragment = hash < 0 ? path : path.substring(0, hash);
            HttpResponse<String> response = client.send(
                    HttpRequest.newBuilder().uri(URI.create(baseUrl + withoutFragment)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertTrue(response.statusCode() < 400, "content/redirects/" + file + " leads to " + String.join(" -> ", visited)
                    + ", which is " + response.statusCode() + ": point its newUrl at a page that exists");

            // the target may itself be a redirect, to this site or another one
            Matcher refresh = META_REFRESH.matcher(response.body());
            if (!refresh.find()) {
                return;
            }
            // stubs write the site's own pages as absolute URLs on the configured site.url
            String next = refresh.group(1);
            String siteUrl = ConfigProvider.getConfig().getValue("site.url", String.class).replaceAll("/+$", "");
            for (String root : List.of(siteUrl, baseUrl.replaceAll("/+$", ""))) {
                if (next.startsWith(root + "/")) {
                    next = next.substring(root.length());
                }
            }
            if (!next.startsWith("/")) {
                return;
            }
            path = next;
        }
        fail("content/redirects/" + file + " leads through more than " + MAX_HOPS + " redirects: "
                + String.join(" -> ", visited));
    }
}
