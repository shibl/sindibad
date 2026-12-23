package org.sindibad.android.web;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Insets;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class WebGameActivity extends Activity {
    private static final int SEA_BLUE = 0xff1f86b0;
    private static final Map<String, String> NO_CACHE;
    static {
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("X-Content-Type-Options", "nosniff");
        NO_CACHE = Collections.unmodifiableMap(headers);
    }
    private WebView game;

    @SuppressWarnings("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        FrameLayout host = new FrameLayout(this);
        host.setBackgroundColor(SEA_BLUE);
        if (Build.VERSION.SDK_INT >= 30) setEdgeToEdge(host);
        game = new WebView(this);
        game.setBackgroundColor(SEA_BLUE);
        host.addView(game, new FrameLayout.LayoutParams(-1, -1));
        setContentView(host);

        WebSettings settings = game.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);
        // Same viewport scale and pinch behavior as the page's viewport meta tag.
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        AssetManager assets = getApplicationContext().getAssets();
        game.setWebChromeClient(new WebChromeClient());
        game.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return bundledResponse(assets, request);
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                String path = BundleRoutes.assetPath(url.toString());
                if (BundleRoutes.BRIEF.equals(path)) {
                    if (request.isForMainFrame() && request.hasGesture()) openBrief();
                    return true;
                }
                if (path != null) return false;
                if (request.isForMainFrame() && request.hasGesture()
                        && "https".equals(url.getScheme()) && "github.com".equals(url.getHost())) {
                    openExternal(new Intent(Intent.ACTION_VIEW, url), "لا يوجد متصفّح لفتح الرابط.");
                }
                return true;
            }
        });
        // The packaged web game keeps its own service worker. Serve its fetches
        // from the same bundled origin without making a network request.
        ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                return bundledResponse(assets, request);
            }
        });
        if (state == null || game.restoreState(state) == null) game.loadUrl(BundleRoutes.ENTRY);
        if (Build.VERSION.SDK_INT >= 33) registerBackCallback();
        hideSystemBars();
    }

    static WebResourceResponse bundledResponse(AssetManager assets, WebResourceRequest request) {
        String path = BundleRoutes.assetPath(request.getUrl().toString());
        if (path != null && "GET".equals(request.getMethod())) {
            String mime = BundleRoutes.mimeType(path);
            String charset = mime.startsWith("text/") || mime.startsWith("application/javascript")
                || mime.endsWith("+json") || mime.endsWith("+xml") ? "UTF-8" : null;
            try {
                return new WebResourceResponse(mime, charset, 200, "OK", NO_CACHE, assets.open(path));
            } catch (IOException notBundled) {
                // Nothing falls through to the network.
            }
        }
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", NO_CACHE,
            new ByteArrayInputStream("Not found".getBytes(StandardCharsets.UTF_8)));
    }

    private void openBrief() {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(ProjectBriefProvider.URI, "application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        openExternal(intent, "لا يوجد تطبيق لفتح ملف PDF.");
    }

    private void openExternal(Intent intent, String missing) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, missing, Toast.LENGTH_SHORT).show();
        }
    }

    @TargetApi(30)
    private void setEdgeToEdge(FrameLayout host) {
        getWindow().setDecorFitsSystemWindows(false);
        host.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideSystemBars();
    }

    @TargetApi(33)
    private void registerBackCallback() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goBack(); }

    private void goBack() {
        // Going back through browser history also triggers the original game's popstate handler.
        if (game != null && game.canGoBack()) game.goBack();
        else finish();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (game != null) game.saveState(state);
        super.onSaveInstanceState(state);
    }

    @Override protected void onPause() {
        if (game != null) game.onPause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (game != null) game.onResume();
    }

    @Override protected void onDestroy() {
        if (game != null) {
            ((FrameLayout) game.getParent()).removeView(game);
            game.destroy();
            game = null;
        }
        super.onDestroy();
    }
}
