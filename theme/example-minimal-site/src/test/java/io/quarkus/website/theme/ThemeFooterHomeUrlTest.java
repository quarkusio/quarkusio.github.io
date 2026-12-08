package io.quarkus.website.theme;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/**
 * A subsite served under a root path can point the footer's Quarkus links at its own home with
 * {@code quarkus-website-theme.footer-home-url}, which follows the root path, while the header menus keep
 * pointing at quarkus.io.
 */
@QuarkusTest
@RoqAndRoll(port = 8085)
@TestProfile(ThemeFooterHomeUrlTest.SubsiteProfile.class)
class ThemeFooterHomeUrlTest {

    public static class SubsiteProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "quarkus.http.root-path", "/foo",
                    "quarkus-website-theme.footer-home-url", "/");
        }
    }

    @Test
    void footerLinksQuarkusToTheSiteHome() {
        String html = ThemeSite.indexHtml();
        for (String expected : new String[] {
                "<a href=\"/foo/\"><img loading=\"lazy\"",
                "Copyright © <a href=\"/foo/\">Quarkus</a>",
                // The header is not affected
                "<a href=\"https://quarkus.io/about\"" }) {
            assertTrue(html.contains(expected), "expected " + expected + " in the page");
        }
    }
}
