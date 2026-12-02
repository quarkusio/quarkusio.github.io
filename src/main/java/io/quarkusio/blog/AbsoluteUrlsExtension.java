package io.quarkusio.blog;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.quarkus.qute.TemplateExtension;

/**
 * Makes the {@code src}, {@code href} and {@code poster} attributes of rendered HTML absolute.
 * <p>
 * Posts that live in a folder reference their images relatively (e.g. {@code <img src="diagram.webp">}).
 * That works on the post page, but not where the HTML is embedded elsewhere, such as the RSS feed,
 * where readers would resolve it against the feed URL.
 */
@TemplateExtension
public class AbsoluteUrlsExtension {

    private static final Pattern URL_ATTRIBUTE = Pattern.compile("(\\s(?:src|href|poster)=)([\"'])(.*?)\\2",
            Pattern.CASE_INSENSITIVE);

    /**
     * Usage in Qute: {@code {post.content.absoluteUrls(post.url.absolute)}}
     *
     * @param html the rendered HTML
     * @param baseUrl the absolute URL of the page the HTML belongs to
     */
    static String absoluteUrls(Object html, Object baseUrl) {
        if (html == null) {
            return "";
        }
        String text = html.toString();
        if (baseUrl == null) {
            return text;
        }
        URI base = URI.create(baseUrl.toString());
        Matcher m = URL_ATTRIBUTE.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + m.group(2)
                    + resolve(base, m.group(3)) + m.group(2)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String resolve(URI base, String url) {
        if (url.isEmpty() || url.startsWith("#") || url.startsWith("//")
                || url.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")) {
            return url;
        }
        try {
            return base.resolve(url).toString();
        } catch (IllegalArgumentException e) {
            return url;
        }
    }
}
