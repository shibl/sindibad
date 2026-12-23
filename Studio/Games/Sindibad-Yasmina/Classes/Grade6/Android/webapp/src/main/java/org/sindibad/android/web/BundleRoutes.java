package org.sindibad.android.web;

import java.net.URI;
import java.util.Locale;

final class BundleRoutes {
    static final String ORIGIN = "https://appassets.androidplatform.net";
    static final String ENTRY = ORIGIN + "/Web/";
    static final String BRIEF = "docs/original-project-brief.pdf";
    private static final String AUTHORITY = "appassets.androidplatform.net";

    private BundleRoutes() {}

    static String assetPath(String address) {
        final URI url;
        try {
            url = URI.create(address);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!"https".equals(url.getScheme()) || !AUTHORITY.equals(url.getRawAuthority())) return null;
        String path = url.getRawPath();
        if ("/Web/".equals(path) || "/Web".equals(path)) return "Web/index.html";
        if (!path.startsWith("/Web/") && !path.startsWith("/docs/")) return null;
        path = path.substring(1);
        // Only literal packaged paths. In particular, encoded separators and dot segments are not aliases.
        for (String segment : path.split("/", -1)) {
            if (!segment.matches("[A-Za-z0-9_.+-]+") || ".".equals(segment) || "..".equals(segment)) return null;
        }
        return path;
    }

    static String mimeType(String path) {
        String name = path.toLowerCase(Locale.ROOT);
        if (name.endsWith(".html")) return "text/html";
        if (name.endsWith(".js")) return "application/javascript";
        if (name.endsWith(".css")) return "text/css";
        if (name.endsWith(".json")) return "application/manifest+json";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg")) return "image/jpeg";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".woff2")) return "font/woff2";
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }
}
