package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;

import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class GuidesPageBrowserTest extends BrowserTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "/guides/",
            "/version/main/guides/"
    })
    void guidesSearchFiltersResults(String path) {
        page.navigate(baseUrl + path);

        Locator searchInput = page.locator("input[type='search']");
        searchInput.waitFor();

        int initialCount = page.locator("qs-guide a").count();
        assertTrue(initialCount >= 50,
                path + ": Expected at least 50 guides before filtering but found " + initialCount);

        searchInput.fill("hibernate");

        // Wait for filtering: either the web component replaces content with search hits,
        // or the local fallback hides non-matching guides
        page.waitForCondition(() -> {
            boolean hasSearchHits = page.locator("[aria-label='Search Hits']").count() > 0;
            boolean guidesFiltered = page.locator("qs-guide a").count() < initialCount;
            return hasSearchHits || guidesFiltered;
        });

        int filteredCount;
        if (page.locator("[aria-label='Search Hits']").count() > 0) {
            filteredCount = page.locator("[aria-label='Search Hits'] .qs-guide").count();
        } else {
            filteredCount = page.locator("qs-guide a").count();
        }

        assertTrue(filteredCount > 0,
                path + ": Expected some guides to match 'hibernate'");
        assertTrue(filteredCount < initialCount,
                path + ": Expected fewer guides after filtering, but got " + filteredCount + " (was " + initialCount + ")");
    }

    @Test
    void guidesIndexWebComponentsAreRegistered() {
        page.navigate(baseUrl + "/guides/");
        page.waitForLoadState();
        Boolean defined = (Boolean) page.evaluate(
                "() => customElements.get('qs-guide') !== undefined");
        assertTrue(defined,
                "The qs-guide custom element is not registered. "
                        + "The search-wc.js script that renders guide type icons may not be loaded.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/guides/",
            "/version/main/guides/"
    })
    void guidesPageSearchFieldIsBlankOnLoad(String path) {
        page.navigate(baseUrl + path);

        // Find the search input in the "By Category" filter bar
        Locator searchInput = page.locator("input[type='search'][name='q']");
        searchInput.waitFor();

        String searchValue = searchInput.inputValue();
        assertEquals("", searchValue,
                path + ": Expected search field to be blank on page load but found: '" + searchValue + "'");
    }
}
