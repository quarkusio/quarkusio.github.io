package io.quarkus.website.theme;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.RestAssured;

/** A site that has its own {@code 404.md} replaces the one the theme provides, and keeps the theme layout. */
@QuarkusTest
@RoqAndRoll(port = 8084)
@TestProfile(ThemeErrorPageOverrideTest.OverrideProfile.class)
class ThemeErrorPageOverrideTest {

    public static class OverrideProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("site.content-dir", "src/test/site-override/content");
        }
    }

    @Test
    void siteErrorPageReplacesTheThemeOne() {
        RestAssured.get("/404.html").then().statusCode(200)
                .body(containsString("<body class=\"error-page\">"))
                .body(containsString("Error 404"))
                .body(containsString("There is no measurement."))
                .body(containsString("Overridden by the site."))
                .body(not(containsString("You have found nowhere.")));
    }
}
