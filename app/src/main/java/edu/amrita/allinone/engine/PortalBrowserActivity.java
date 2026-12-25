package edu.amrita.allinone.engine;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Portal browser backed by Android WebView + androidx.webkit:
 * - No ActionBar + proper status-bar / IME insets so nothing covers the login form.
 * - Chrome-compatible User-Agent and X-Requested-With header disabled.
 * - Dual-delivery JS bridge (@JavascriptInterface + evaluateJavascript polling)
 *   that auto-captures all semesters of attendance/marks and returns to the app.
 */
public final class PortalBrowserActivity extends Activity {
    public static final String EXTRA_MODE = "portal_mode";
    public static final String EXTRA_URL = "portal_url";
    public static final String EXTRA_SECOND_URL = "portal_second_url";
    private static final String BRIDGE_ASSET = "portal-bridge/portal-bridge.js";
    private static final String AUMS_BRIDGE_ASSET = "portal-bridge/aums-bridge.js";
    private static final String AUMS_BLR_HOST = "aumsblr.amrita.edu";
    private static final String CHROME_UA = "Mozilla/5.0 (Linux; Android 10; K) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36";
    private static final String DESKTOP_CHROME_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView webView;
    private ProgressBar progressBar;
    private TextView status;
    private TextView action;
    private String mode;
    private String secondUrl;
    private String payload;
    private String attendancePayload;
    private String bridgeScript;
    private final Map<String, JSONObject> aumsRecordsMap = new LinkedHashMap<>();
    private boolean finished;

    private final Runnable bridgePoller = new Runnable() {
        @Override
        public void run() {
            if (finished || webView == null) return;
            String currentUrl = webView.getUrl();
            if ("aums".equals(mode)) {
                if (currentUrl != null && currentUrl.contains(AUMS_BLR_HOST) && bridgeScript != null) {
                    webView.evaluateJavascript(
                            "(function(){if(!window.__amritaAumsBridgeRunning){return 'inject';}if(typeof window.__amritaAumsScan==='function'){window.__amritaAumsScan();}var q=window.__amritaAumsQueue;if(q&&q.length){var out=JSON.stringify(q);window.__amritaAumsQueue=[];return out;}return '';})()",
                            raw -> {
                                if (finished || webView == null || raw == null || raw.isEmpty() || "null".equals(raw) || "\"\"".equals(raw)) {
                                    return;
                                }
                                try {
                                    Object decoded = new JSONTokener(raw).nextValue();
                                    if ("inject".equals(decoded)) {
                                        webView.evaluateJavascript(bridgeScript, null);
                                    } else if (decoded instanceof String && ((String) decoded).startsWith("[")) {
                                        JSONArray arr = new JSONArray((String) decoded);
                                        for (int i = 0; i < arr.length(); i++) {
                                            String item = arr.optString(i);
                                            if (item != null && !item.isEmpty()) {
                                                try {
                                                    JSONObject wrapped = new JSONObject(item);
                                                    if (wrapped.has("_type")) {
                                                        handleBridgePayload(wrapped.optString("_type"), wrapped.optString("_data"));
                                                    } else {
                                                        handleBridgePayload("aums_record", item);
                                                    }
                                                } catch (JSONException e) {
                                                    handleBridgePayload("aums_record", item);
                                                }
                                            }
                                        }
                                    }
                                } catch (Exception ignored) {
                                }
                            });
                }
                handler.postDelayed(this, 1000);
                return;
            }
            if (currentUrl != null && currentUrl.contains("students.amrita.edu")) {
                if (mode.equals("login") && isAuthenticatedPortalUrl(currentUrl)) {
                    status.setText("Signed in — returning…");
                    finishWithPayload();
                    return;
                }
                if (!mode.equals("login") && bridgeScript != null) {
                    // Ensure bridge is injected even if onPageFinished hasn't fired yet
                    webView.evaluateJavascript(
                            "(function(){return !!window.__amritaPortalBridgeInstalled;})()",
                            installed -> {
                                if (!finished && webView != null && !"true".equals(installed)) {
                                    webView.evaluateJavascript(bridgeScript, null);
                                }
                            });
                    // Poll ready payload directly via evaluateJavascript (works even if JS interface fails)
                    webView.evaluateJavascript(
                            "(function(){var p=window.__amritaReadyPayload;if(p){window.__amritaReadyPayload=null;return p;}return '';})()",
                            raw -> {
                                if (finished || raw == null || raw.isEmpty() || "null".equals(raw) || "\"\"".equals(raw)) {
                                    return;
                                }
                                try {
                                    Object decoded = new JSONTokener(raw).nextValue();
                                    if (decoded instanceof String && !((String) decoded).isEmpty()) {
                                        JSONObject obj = new JSONObject((String) decoded);
                                        handleBridgePayload(obj.optString("type"), obj.optString("dataJson"));
                                    }
                                } catch (Exception ignored) {
                                }
                            });
                }
            }
            handler.postDelayed(this, 650);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) mode = "login";
        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url == null) url = "https://students.amrita.edu/client/index";
        secondUrl = getIntent().getStringExtra(EXTRA_SECOND_URL);

        // Light status bar icons on white top bar
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
        }

        bridgeScript = loadBridgeScript();
        buildUi();
        configureWebView();
        webView.loadUrl(normalize(url));
        handler.postDelayed(bridgePoller, 800);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        // Apply system bar + keyboard (IME) insets so the top bar & WebView never overlap them
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets sys = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(sys.left, sys.top, sys.right, Math.max(sys.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });

        // Slim 44dp top bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.parseColor("#F8F9FA"));
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));

        TextView close = new TextView(this);
        close.setText("×");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        close.setTextColor(Color.parseColor("#333333"));
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> cancel());
        bar.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));

        status = new TextView(this);
        status.setText(initialStatusText());
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setTextColor(Color.parseColor("#1F2937"));
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(dp(6), 0, dp(6), 0);
        bar.addView(status, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        action = new TextView(this);
        action.setText(("login".equals(mode) || "aums".equals(mode)) ? "Done" : "Retry");
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        action.setTextColor(Color.parseColor("#BF0C4F"));
        action.setPadding(dp(10), dp(6), dp(10), dp(6));
        action.setVisibility(View.VISIBLE);
        action.setOnClickListener(v -> {
            if ("login".equals(mode) || "aums".equals(mode) || payload != null) {
                finishWithPayload();
            } else if (webView != null && bridgeScript != null) {
                status.setText("Retrying sync…");
                webView.evaluateJavascript(
                        "window.__amritaPortalSentKeys={};window.__amritaPortalInFlight={};window.__amritaPortalBridgeInstalled=false;",
                        ignored -> {
                            if (webView != null && bridgeScript != null) {
                                webView.evaluateJavascript(bridgeScript, null);
                            }
                        });
            }
        });
        bar.addView(action, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
    }

    private String initialStatusText() {
        switch (mode) {
            case "login":
                return "Sign in to MyAmrita";
            case "attendance":
                return "Syncing attendance…";
            case "marks":
                return "Syncing marks…";
            case "both":
                return "Syncing attendance (1/2)…";
            case "aums":
                return "Sign in to AUMS Bengaluru";
            default:
                return "Loading portal…";
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setUserAgentString("aums".equals(mode) ? DESKTOP_CHROME_UA : CHROME_UA);
        if ("aums".equals(mode)) {
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
            settings.setBuiltInZoomControls(true);
            settings.setDisplayZoomControls(false);
        }

        // Suppress X-Requested-With header so Microsoft SSO / portal doesn't block WebView
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, Collections.emptySet());
        }

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        webView.addJavascriptInterface(new PortalJsBridge(), "AndroidPortalBridge");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress < 100 ? View.VISIBLE : View.INVISIBLE);
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String uri = request.getUrl().toString();
                if (uri.startsWith("http://students.amrita.edu") || uri.startsWith("http://" + AUMS_BLR_HOST)) {
                    view.loadUrl(uri.replaceFirst("http://", "https://"));
                    return true;
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (url == null) return;
                if ("aums".equals(mode)) {
                    if (url.contains("/cas/login")) {
                        status.setText("Sign in to AUMS Bengaluru");
                    } else if (url.contains(AUMS_BLR_HOST) && aumsRecordsMap.isEmpty()) {
                        status.setText("Auto-syncing AUMS Bengaluru…");
                    }
                    return;
                }
                if (url.contains("login.microsoftonline.com")) {
                    status.setText("Complete Microsoft SSO & MFA");
                } else if (mode.equals("both") && attendancePayload != null) {
                    status.setText("Syncing marks (2/2)…");
                } else if (url.contains("students.amrita.edu")) {
                    status.setText(initialStatusText());
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (url == null || finished) return;

                if ("aums".equals(mode)) {
                    if (url.contains(AUMS_BLR_HOST) && bridgeScript != null) {
                        view.evaluateJavascript(bridgeScript, null);
                    }
                    return;
                }

                if (mode.equals("login") && isAuthenticatedPortalUrl(url)) {
                    status.setText("Signed in — returning…");
                    finishWithPayload();
                    return;
                }

                if (url.contains("students.amrita.edu") && bridgeScript != null) {
                    view.evaluateJavascript(bridgeScript, null);
                }
            }
        });
    }

    private boolean isAuthenticatedPortalUrl(String url) {
        String lower = url.toLowerCase();
        return lower.contains("students.amrita.edu/client/")
                && !lower.contains("login")
                && !lower.contains("auth")
                && !lower.contains("signin");
    }

    private void handleBridgePayload(String type, String dataJson) {
        if (finished || type == null || dataJson == null || dataJson.isEmpty()) return;

        if ("aums".equals(mode) && "aums_done".equals(type)) {
            if (!aumsRecordsMap.isEmpty()) {
                status.setText("AUMS synced — returning to app…");
                finishWithPayload();
            }
            return;
        }

        if ("aums".equals(mode) && "aums_record".equals(type)) {
            try {
                JSONObject rec = new JSONObject(dataJson);
                String kind = rec.optString("kind", "");
                String semValue = rec.optString("semValue", "");
                if (!kind.isEmpty() && !semValue.isEmpty()) {
                    aumsRecordsMap.put(kind + "|" + semValue, rec);
                    JSONArray arr = new JSONArray();
                    for (JSONObject item : aumsRecordsMap.values()) {
                        arr.put(item);
                    }
                    JSONObject wrapper = new JSONObject();
                    wrapper.put("records", arr);
                    payload = wrapper.toString();
                    int count = aumsRecordsMap.size();
                    action.setText("Done (" + count + ")");
                    status.setText("AUMS synced " + count + " record" + (count == 1 ? "" : "s") + " — tap Done");
                }
            } catch (JSONException ignored) {
            }
            return;
        }

        if ("both".equals(mode)) {
            if ("attendance".equals(type) && attendancePayload == null) {
                attendancePayload = dataJson;
                status.setText("Attendance synced — loading marks (2/2)…");
                String nextUrl = (secondUrl != null && !secondUrl.isEmpty())
                        ? secondUrl
                        : "https://students.amrita.edu/client/mark";
                if (webView != null) {
                    webView.loadUrl(normalize(nextUrl));
                }
                return;
            }
            if ("marks".equals(type) && attendancePayload != null) {
                try {
                    JSONObject combined = new JSONObject();
                    combined.put("attendance", new JSONObject(attendancePayload));
                    combined.put("marks", new JSONObject(dataJson));
                    payload = combined.toString();
                    status.setText("Synced — returning to app…");
                    finishWithPayload();
                } catch (JSONException ignored) {
                }
            }
        } else if (mode.equals(type)) {
            payload = dataJson;
            status.setText("Synced — returning to app…");
            finishWithPayload();
        }
    }

    public final class PortalJsBridge {
        @JavascriptInterface
        public void postMessage(String type, String dataJson) {
            if (type == null || dataJson == null) return;
            runOnUiThread(() -> handleBridgePayload(type, dataJson));
        }

        @JavascriptInterface
        public void onStatus(String message) {
            if (message == null || message.isEmpty()) return;
            runOnUiThread(() -> {
                if (!finished && status != null) {
                    status.setText(message);
                }
            });
        }
    }

    private String loadBridgeScript() {
        String asset = "aums".equals(mode) ? AUMS_BRIDGE_ASSET : BRIDGE_ASSET;
        try (InputStream is = getAssets().open(asset);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (IOException e) {
            return null;
        }
    }

    private void finishWithPayload() {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(bridgePoller);
        CookieManager.getInstance().flush();
        GeckoPortalCoordinator.complete(mode, payload);
        setResult(RESULT_OK);
        finish();
    }

    private void cancel() {
        if (finished) return;
        finished = true;
        handler.removeCallbacks(bridgePoller);
        GeckoPortalCoordinator.cancel(mode);
        setResult(RESULT_CANCELED);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            cancel();
        }
    }

    @Override
    protected void onPause() {
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(bridgePoller);
        if (webView != null) {
            webView.stopLoading();
            webView.removeJavascriptInterface("AndroidPortalBridge");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private static String normalize(String value) {
        if (value.startsWith("http://students.amrita.edu") || value.startsWith("http://" + AUMS_BLR_HOST)) {
            return value.replaceFirst("http://", "https://");
        }
        return value;
    }
}
