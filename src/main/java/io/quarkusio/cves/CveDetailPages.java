package io.quarkusio.cves;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.quarkiverse.roq.generator.runtime.RoqSelection;
import io.quarkiverse.roq.generator.runtime.SelectedPath;
import io.quarkus.qute.Location;
import io.quarkus.qute.Template;
import io.vertx.core.http.HttpMethod;
import io.vertx.ext.web.Router;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * Serves and statically generates individual Quarkus security advisory pages at
 * {@code /cves/detail/<cve-id>/} for every advisory defined in {@code _data/cna-advisories.yaml}.
 */
@ApplicationScoped
public class CveDetailPages {

    @Inject
    CveList cveList;

    @Inject
    @Location("cves-detail.html")
    Template detailTemplate;

    void registerRoutes(@Observes Router router) {
        router.route(HttpMethod.GET, "/cves/detail/:id/").handler(this::handleDetail);
        router.route(HttpMethod.GET, "/cves/detail/:id").handler(this::handleDetail);
    }

    private void handleDetail(io.vertx.ext.web.RoutingContext rc) {
        String rawId = rc.pathParam("id");
        if (rawId == null || rawId.isBlank()) {
            rc.next();
            return;
        }
        String anchor = rawId.trim().toLowerCase(Locale.ROOT);
        CveList.DetailView detail = cveList.detailByAnchor(anchor).orElse(null);
        if (detail == null) {
            rc.next();
            return;
        }
        String pageUrl = "/cves/detail/" + detail.entry().anchorId() + "/";
        String html = detailTemplate
                .data("detail", detail)
                .data("page", Map.of("url", pageUrl))
                .render();
        rc.response()
                .putHeader("Content-Type", "text/html; charset=UTF-8")
                .end(html);
    }

    @Produces
    @Singleton
    RoqSelection cveDetailSelection() {
        List<SelectedPath> paths = cveList.detailViews().stream()
                .map(d -> SelectedPath.builder()
                        .path("/cves/detail/" + d.entry().anchorId() + "/")
                        .outputPath("cves/detail/" + d.entry().anchorId() + "/index.html")
                        .build())
                .toList();
        return new RoqSelection(paths);
    }
}
