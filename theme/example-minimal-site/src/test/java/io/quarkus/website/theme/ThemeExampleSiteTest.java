package io.quarkus.website.theme;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import org.junit.jupiter.api.Test;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;

/**
 * Checks that the example site, generated with the packaged theme jar, renders the theme.
 * <p>
 * quarkus.io uses the theme sources in place, so this is the check that the jar works in another site.
 */
@QuarkusTest
@RoqAndRoll
class ThemeExampleSiteTest {

    @Test
    void rendersLayoutAndContent() {
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("<div class=\"content\">"))
                .body(containsString("class=\"example-title\">Quarkus theme example"));
    }

    @Test
    void rendersHeaderAndNavigation() {
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("class=\"nav-wrapper\""))
                .body(containsString(">WHAT IS QUARKUS?</a>"))
                .body(containsString("<a href=\"https://quarkus.io/about\""))
                .body(containsString("button-cta secondary white\">START CODING"))
                .body(containsString("id='theme-toggle'"));
    }

    @Test
    void rendersFooter() {
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("Example footer text"))
                .body(containsString("class=\"content cf-footer\""));
    }

    @Test
    void footerLinksQuarkusToQuarkusIo() {
        // Like the header, unless quarkus-website-theme.links-url is set
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("<a href=\"https://quarkus.io/\"><img loading=\"lazy\""))
                .body(containsString("Copyright © <a href=\"https://quarkus.io/\">Quarkus</a>"));
    }

    @Test
    void addsSiteScriptsAfterTheThemeScripts() {
        String html = RestAssured.get("/extra-scripts/").then().statusCode(200).extract().asString();
        int themeScript = html.indexOf("/assets/javascript/mobile-nav.js");
        int siteScript = html.indexOf("window.exampleExtraScript = true;");
        org.junit.jupiter.api.Assertions.assertTrue(themeScript > 0, "theme scripts kept");
        org.junit.jupiter.api.Assertions.assertTrue(siteScript > themeScript, "site script after the theme scripts");
        RestAssured.get("/").then().statusCode(200)
                .body(not(containsString("window.exampleExtraScript")));
    }

    @Test
    void leavesNoUnprocessedExpressions() {
        // If templates/.qute is missing from the jar, the {=...} syntax is not processed
        RestAssured.get("/").then().statusCode(200)
                .body(not(containsString("{=")));
    }

    @Test
    void themeAssetsAreServed() {
        RestAssured.get("/assets/javascript/colormode.js").then().statusCode(200)
                .body(containsString("function setTheme"));
        RestAssured.get("/assets/javascript/mobile-nav.js").then().statusCode(200);
        RestAssured.get("/assets/images/quarkus_logo_horizontal_rgb_reverse.svg").then().statusCode(200);
        RestAssured.get("/assets/images/quarkus_logo_horizontal_rgb_600px_reverse.webp").then().statusCode(200);
        RestAssured.get("/assets/images/bg-footer.webp").then().statusCode(200);
    }

    @Test
    void themeAssetsAreReferencedFromTheSiteRoot() {
        RestAssured.get("/").then().statusCode(200)
                .body(containsString("src=\"/assets/javascript/colormode.js\""))
                .body(containsString("src=\"/assets/javascript/mobile-nav.js\""))
                .body(containsString("src=\"/assets/images/quarkus_logo_horizontal_rgb_600px_reverse.webp\""))
                .body(containsString("src=\"/assets/images/quarkus_logo_horizontal_rgb_reverse.svg\""))
                .body(containsString("--project-footer-background-image: url('/assets/images/bg-footer.webp')"));
    }

    @Test
    void themeStylesAreBundled() {
        String css = ThemeSite.bundledCss();
        org.junit.jupiter.api.Assertions.assertTrue(css.contains(".nav-wrapper"), "theme styles in the bundle");
        org.junit.jupiter.api.Assertions.assertTrue(css.contains("--project-footer-background-image"),
                "footer background custom property in the bundle");
    }

    @Test
    void rendersErrorPageWithDefaultWording() {
        RestAssured.get("/404.html").then().statusCode(200)
                .body(containsString("<body class=\"error-page\">"))
                .body(containsString("<div class=\"grid-wrapper error-page-content\">"))
                .body(containsString("Error 404"))
                .body(containsString("A haiku for you."))
                .body(containsString("You have found nowhere."))
                .body(containsString("The pathway to normal space<br/>is found in the nav."))
                .body(not(containsString("{=")));
        org.junit.jupiter.api.Assertions.assertTrue(ThemeSite.bundledCss().contains(".error-page .error-page-content"),
                "error page styles in the bundle");
    }

    @Test
    void redirectsToAPageOnTheSite() {
        RestAssured.get("/old/").then().statusCode(200)
                .body(containsString("<meta charset=\"utf-8\">"))
                .body(containsString("<title>Redirecting…</title>"))
                .body(containsString("http-equiv=\"refresh\" content=\"0; url=/elsewhere/\">"))
                .body(containsString("<p>Redirecting to <a href=\"/elsewhere/\">/elsewhere/</a>"));
    }

    @Test
    void redirectsToAnExternalUrl() {
        RestAssured.get("/external/").then().statusCode(200)
                .body(containsString("content=\"0; url=https://example.org/page\""))
                .body(containsString("<link rel=\"canonical\" href=\"https://example.org/page\" />"))
                .body(containsString("<a href=\"https://example.org/page\">https://example.org/page</a>"));
    }
}
