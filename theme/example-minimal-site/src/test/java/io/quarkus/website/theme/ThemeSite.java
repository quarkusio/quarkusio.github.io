package io.quarkus.website.theme;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import io.quarkiverse.roq.testing.RoqLinks;

/** Helpers to look at the generated site on disk. */
final class ThemeSite {

    private ThemeSite() {
    }

    static Path outputDir() {
        return RoqLinks.outputDir();
    }

    /** The content of the generated CSS bundle(s). */
    static String bundledCss() {
        Path bundle = outputDir().resolve("static/bundle");
        try (Stream<Path> files = Files.list(bundle)) {
            StringBuilder css = new StringBuilder();
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".css"))::iterator) {
                css.append(Files.readString(p));
            }
            return css.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String indexHtml() {
        try {
            return Files.readString(outputDir().resolve("index.html"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
