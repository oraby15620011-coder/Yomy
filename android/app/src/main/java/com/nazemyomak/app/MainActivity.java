package com.nazemyomak.app;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.core.splashscreen.SplashScreen;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.WebViewListener;
import com.nazemyomak.app.alarms.NazemAlarmsPlugin;
import com.nazemyomak.app.wellbeing.NazemWellbeingPlugin;

public class MainActivity extends BridgeActivity {

    /** The splash stays until the web page has loaded, never longer than this. */
    private static final long SPLASH_MAX_MS = 2000;
    private volatile boolean webReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splash = SplashScreen.installSplashScreen(this);
        splash.setKeepOnScreenCondition(() -> !webReady);
        new Handler(Looper.getMainLooper()).postDelayed(() -> webReady = true, SPLASH_MAX_MS);

        // App-local plugins have to be registered before the bridge starts.
        registerPlugin(NazemWellbeingPlugin.class);
        registerPlugin(NazemAlarmsPlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        if (getBridge() != null) {
            getBridge().addWebViewListener(new WebViewListener() {
                @Override
                public void onPageCommitVisible(WebView view, String url) {
                    webReady = true;
                }

                @Override
                public void onPageLoaded(WebView webView) {
                    webReady = true;
                }

                // If Android kills the WebView's renderer (low memory, renderer crash), restart the screen
                // instead of letting the whole app crash. All data lives in localStorage, so nothing is lost.
                @Override
                public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail detail) {
                    Log.w("NazemYomak", "WebView renderer gone (crash=" + detail.didCrash() + "), recreating");
                    runOnUiThread(MainActivity.this::recreate);
                    return true;
                }
            });
        }
    }
}
