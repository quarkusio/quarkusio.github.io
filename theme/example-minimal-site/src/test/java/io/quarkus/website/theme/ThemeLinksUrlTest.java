package io.quarkus.website.theme;

import static org.hamcrest.Matchers.containsString;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.RestAssured;

/**
 * quarkus.io (and its localized sites) set {@code quarkus-website-theme.links-url} to {@code /}, so the header and,
 * without {@code quarkus-website-theme.footer-home-url}, the footer's Quarkus links stay on the site.
 */
@QuarkusTest
@RoqAndRoll(port = 8086)
@TestProfile(ThemeLinksUrlTest.QuarkusIoProfile.class)
class ThemeLinksUrlTest {

    public static class QuarkusIoProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("quarkus-website-theme.links-url", "/");
        }
    }

    @Test
    void headerAndFooterLinksStayOnTheSite() {
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("<a href=\"/about\""))
                .body(containsString("<a href=\"/\"><img loading=\"lazy\""))
                .body(containsString("Copyright © <a href=\"/\">Quarkus</a>"));
    }
}
