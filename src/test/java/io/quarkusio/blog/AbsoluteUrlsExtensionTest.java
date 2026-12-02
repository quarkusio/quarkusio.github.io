package io.quarkusio.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AbsoluteUrlsExtensionTest {

    private static final String POST = "https://quarkus.io/blog/my-post/";

    @Test
    void resolvesRelativeImageAgainstPost() {
        assertEquals("<img src=\"https://quarkus.io/blog/my-post/diagram.webp\" alt=\"x\">",
                AbsoluteUrlsExtension.absoluteUrls("<img src=\"diagram.webp\" alt=\"x\">", POST));
    }

    @Test
    void resolvesRootRelativeAgainstSite() {
        assertEquals("<a href=\"https://quarkus.io/guides/cdi\">cdi</a>",
                AbsoluteUrlsExtension.absoluteUrls("<a href=\"/guides/cdi\">cdi</a>", POST));
    }

    @Test
    void leavesAbsoluteAndSpecialUrlsAlone() {
        String html = "<a href=\"https://example.com/x\">a</a><a href=\"#section\">b</a>"
                + "<a href=\"mailto:a@b.c\">c</a><img src='//cdn.example.com/y.png'>";
        assertEquals(html, AbsoluteUrlsExtension.absoluteUrls(html, POST));
    }

    @Test
    void keepsQuoteStyleAndOtherAttributes() {
        assertEquals("<img class=\"a\" src='https://quarkus.io/blog/my-post/sub/b.png' data-src=\"c.png\">",
                AbsoluteUrlsExtension.absoluteUrls("<img class=\"a\" src='sub/b.png' data-src=\"c.png\">", POST));
    }

    @Test
    void resolvesVideoPoster() {
        assertEquals("<video poster=\"https://quarkus.io/blog/my-post/p.jpg\"><source src=\"https://quarkus.io/blog/my-post/v.mp4\"></video>",
                AbsoluteUrlsExtension.absoluteUrls("<video poster=\"p.jpg\"><source src=\"v.mp4\"></video>", POST));
    }
}
