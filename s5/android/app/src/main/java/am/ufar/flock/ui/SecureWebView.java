package am.ufar.flock.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONObject;

/**
 * Creates the locked-down WebView that shows the app screen (Factory).
 *
 * <ul>
 *   <li>Pages are served from the app's own assets over a virtual https origin
 *       ({@link WebViewAssetLoader}), so the Content-Security-Policy in index.html works and
 *       file:// access can stay disabled.</li>
 *   <li>Navigation to any other site is blocked; no file/content access, no geolocation,
 *       no pop-up windows, no mixed content.</li>
 *   <li>The JavaScript bridge is the only way the page can reach Java ({@link FlockBridge}).</li>
 *   <li>Java -> page data is passed as a JSON string literal and parsed with JSON.parse,
 *       never concatenated into code.</li>
 * </ul>
 */
public final class SecureWebView {
    static final String HOST = "appassets.androidplatform.net";
    static final String START_URL = "https://" + HOST + "/assets/index.html";

    private SecureWebView() {}

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    public static WebView create(Context context, FlockBridge bridge) {
        WebView web = new WebView(context);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);                       // needed for our own page only
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setDomStorageEnabled(false);                      // the page keeps no data

        boolean debuggable = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        WebView.setWebContentsDebuggingEnabled(debuggable); // chrome://inspect only in debug builds

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(context))
                .build();
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !isOwnPage(request.getUrl());        // true = block
            }
        });

        web.addJavascriptInterface(bridge, "FlockBridge");
        web.loadUrl(START_URL);
        return web;
    }

    /** Sends the screen state to the page safely. Call on the main thread. */
    public static void render(WebView web, ScreenState state) {
        String literal = JSONObject.quote(state.toJson());  // JSON text as an escaped JS string
        web.evaluateJavascript("window.flock && window.flock.render(JSON.parse(" + literal + "))", null);
    }

    static boolean isOwnPage(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && HOST.equals(uri.getHost());
    }
}