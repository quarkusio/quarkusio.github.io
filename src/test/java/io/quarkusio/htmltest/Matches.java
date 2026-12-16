package io.quarkusio.htmltest;

import java.util.List;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.Elements;
import org.jsoup.select.NodeFilter;

/**
 * The elements a selector matched. Like a Playwright {@code Locator}, it is happy to match nothing, so that a test
 * can assert on {@link #count()}; unlike one, it never waits.
 */
public final class Matches {

    private static final java.util.Set<String> BLOCK_TAGS = java.util.Set.of("address", "article", "aside",
            "blockquote", "br", "dd", "div", "dl", "dt", "fieldset", "figcaption", "figure", "footer", "form",
            "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li", "main", "nav", "ol", "p", "pre", "section",
            "table", "tr", "ul");

    private final Elements elements;
    private final String description;

    Matches(Elements elements, String description) {
        this.elements = elements;
        this.description = description;
    }

    public int count() {
        return elements.size();
    }

    public boolean exists() {
        return !elements.isEmpty();
    }

    public Matches first() {
        return new Matches(elements.isEmpty() ? new Elements() : new Elements(elements.first()), description + " >> first");
    }

    public Matches last() {
        return new Matches(elements.isEmpty() ? new Elements() : new Elements(elements.last()), description + " >> last");
    }

    public Matches nth(int index) {
        if (index < 0 || index >= elements.size()) {
            throw new IndexOutOfBoundsException(
                    "Asked for match " + index + " of '" + description + "' but there are " + elements.size());
        }
        return new Matches(new Elements(elements.get(index)), description + " >> nth=" + index);
    }

    /** Narrows to the descendants of these elements that match another selector. */
    public Matches locator(String cssSelector) {
        return new Matches(elements.select(cssSelector), description + " >> " + cssSelector);
    }

    public List<Matches> all() {
        return elements.stream().map(e -> new Matches(new Elements(e), description)).toList();
    }

    /** The attribute of the first match, or null if there is no match or the attribute is absent. */
    public String getAttribute(String name) {
        Element first = elements.first();
        return first != null && first.hasAttr(name) ? first.attr(name) : null;
    }

    public boolean hasAttribute(String name) {
        Element first = elements.first();
        return first != null && first.hasAttr(name);
    }

    public boolean hasClass(String className) {
        Element first = elements.first();
        return first != null && first.hasClass(className);
    }

    public boolean isChecked() {
        return hasAttribute("checked");
    }

    /** All text inside the first match, untrimmed and with the source's whitespace, like {@code textContent}. */
    public String textContent() {
        Element first = elements.first();
        if (first == null) {
            throw new AssertionError("Nothing matched '" + description + "'");
        }
        return first.wholeText();
    }

    /**
     * The text of the first match as a reader would see it: whitespace collapsed, with line breaks where a block
     * element or {@code <br>} ends and tabs between table cells. This approximates a browser's {@code innerText}.
     * It leaves out what a browser never renders ({@code <template>} content and elements with a {@code hidden}
     * attribute), but it does not know about CSS, so anything a stylesheet hides is still included.
     */
    public String innerText() {
        Element first = elements.first();
        if (first == null) {
            throw new AssertionError("Nothing matched '" + description + "'");
        }
        StringBuilder out = new StringBuilder();
        first.filter(new NodeFilter() {
            @Override
            public FilterResult head(Node node, int depth) {
                if (node instanceof TextNode text) {
                    appendText(text);
                } else if (node instanceof Element el) {
                    // the matched element itself is kept, like innerText on a hidden element in a browser
                    if (depth > 0 && isNeverRendered(el)) {
                        return FilterResult.SKIP_ENTIRELY;
                    }
                    if (BLOCK_TAGS.contains(el.normalName())) {
                        newline();
                    } else if (isTableCell(el) && isTableCell(el.previousElementSibling())) {
                        stripTrailingSpaces();
                        out.append('\t');
                    }
                }
                return FilterResult.CONTINUE;
            }

            @Override
            public FilterResult tail(Node node, int depth) {
                if (node instanceof Element el && BLOCK_TAGS.contains(el.normalName())) {
                    newline();
                }
                return FilterResult.CONTINUE;
            }

            private void appendText(TextNode text) {
                Element parent = (Element) text.parent();
                if (parent != null && parent.closest("pre") != null) {
                    out.append(text.getWholeText());
                    return;
                }
                String whole = text.getWholeText();
                String collapsed = whole.strip().replaceAll("\\s+", " ");
                boolean atBreak = out.isEmpty() || Character.isWhitespace(out.charAt(out.length() - 1));
                if (!atBreak && !whole.isEmpty() && Character.isWhitespace(whole.charAt(0))) {
                    out.append(' ');
                }
                out.append(collapsed);
                if (!collapsed.isEmpty() && Character.isWhitespace(whole.charAt(whole.length() - 1))) {
                    out.append(' ');
                }
            }

            private void newline() {
                stripTrailingSpaces();
                if (!out.isEmpty() && out.charAt(out.length() - 1) != '\n') {
                    out.append('\n');
                }
            }

            private void stripTrailingSpaces() {
                while (!out.isEmpty() && out.charAt(out.length() - 1) == ' ') {
                    out.setLength(out.length() - 1);
                }
            }
        });
        return out.toString().strip();
    }

    private static boolean isNeverRendered(Element el) {
        return el.normalName().equals("template") || el.hasAttr("hidden");
    }

    private static boolean isTableCell(Element el) {
        return el != null && (el.normalName().equals("td") || el.normalName().equals("th"));
    }

    @Override
    public String toString() {
        return "Matches[" + description + ": " + elements.size() + "]";
    }
}
