package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkusio.htmltest.Matches;
import io.quarkusio.htmltest.HtmlPage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.quarkusio.UnrenderedMarkupDetector.assertDoesNotContainRawHtml;
import static io.quarkusio.UnrenderedMarkupDetector.assertDoesNotContainUnrenderedMarkup;
import static io.quarkusio.UnrenderedMarkupDetector.findUnresolvedPlaceholders;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class WorkingGroupsPageTest extends HtmlTest {

    public static final String WORKING_GROUPS_PATH = "/working-groups/";

    @Test
    void workingGroupsPageListsAtLeastFive() {
        HtmlPage page = visit(WORKING_GROUPS_PATH);
        int count = page.locator(".card .card-title").count();
        assertTrue(count >= 5,
                "Expected at least 5 working groups but found " + count);
    }

    @Test
    void workingGroupsPageDoesNotContainUnrenderedMarkup() {
        HtmlPage page = visit(WORKING_GROUPS_PATH);
        assertDoesNotContainUnrenderedMarkup(page, "Working groups page");
    }

    @Test
    void workingGroupsPageDoesNotContainRawHtmlTags() {
        HtmlPage page = visit(WORKING_GROUPS_PATH);
        assertDoesNotContainRawHtml(page, "Working groups page");
    }

    @Test
    void workingGroupsCardsDoNotContainUnresolvedPlaceholders() {
        HtmlPage page = visit(WORKING_GROUPS_PATH);
        Matches cards = page.locator(".card");
        int count = cards.count();
        assertTrue(count >= 1, "Expected at least 1 card");
        for (int i = 0; i < count; i++) {
            String text = cards.nth(i).innerText().trim();
            List<String> findings = findUnresolvedPlaceholders(text);
            assertTrue(findings.isEmpty(),
                    "Card " + i + " contains unresolved placeholders: " + findings);
        }
    }

    @Test
    void workingGroupsCardsHaveDistinctTitles() {
        HtmlPage page = visit(WORKING_GROUPS_PATH);
        Matches titles = page.locator(".card .card-title");
        int count = titles.count();
        assertTrue(count >= 5, "Expected at least 5 card titles");
        long distinctCount = java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> titles.nth(i).innerText().trim())
                .distinct()
                .count();
        assertTrue(distinctCount >= 5,
                "Expected at least 5 distinct card titles but found " + distinctCount
                        + " (all cards having the same title suggests unresolved template data)");
    }
}
