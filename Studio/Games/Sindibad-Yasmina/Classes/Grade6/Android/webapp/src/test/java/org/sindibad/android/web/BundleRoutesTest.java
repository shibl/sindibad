package org.sindibad.android.web;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BundleRoutesTest {
    @Test void theSameWebPathsResolveOffline() {
        assertEquals("Web/index.html", BundleRoutes.assetPath(BundleRoutes.ENTRY));
        assertEquals("Web/core/map.js", BundleRoutes.assetPath(BundleRoutes.ENTRY + "core/map.js?rev=1"));
        assertEquals("Web/service-worker.js", BundleRoutes.assetPath(BundleRoutes.ENTRY + "service-worker.js"));
        assertEquals(BundleRoutes.BRIEF, BundleRoutes.assetPath(BundleRoutes.ORIGIN + "/" + BundleRoutes.BRIEF));
        assertEquals("application/javascript", BundleRoutes.mimeType("Web/app.js"));
        assertEquals("font/woff2", BundleRoutes.mimeType("Web/fonts/baloo.woff2"));
    }

    @Test void packagedOriginDoesNotResolveOutsideFiles() {
        for (String url : new String[]{
            "file:///android_asset/Web/index.html", "http://appassets.androidplatform.net/Web/",
            "https://appassets.androidplatform.net.evil.test/Web/", "https://appassets.androidplatform.net:8443/Web/",
            BundleRoutes.ENTRY + "../private/file", BundleRoutes.ENTRY + "%2e%2e/secret",
            BundleRoutes.ORIGIN + "/private/file",
        }) assertNull(BundleRoutes.assetPath(url), url);
    }
}
