package co.linolife.app;

import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.animation.ValueAnimator;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.view.animation.DecelerateInterpolator;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import androidx.core.splashscreen.SplashScreen;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;

public class MainActivity extends BridgeActivity {
    private final Handler startupHandler = new Handler(Looper.getMainLooper());
    private FrameLayout startupCover;
    private LinearLayout recovery;
    private ImageView startupLogo;
    private ProgressBar startupProgress;
    private long startupShownAt;
    private boolean startupReady;
    private final Runnable revealContent = () -> {
        if (startupCover == null) return;
        startupCover.animate().alpha(0).setDuration(ValueAnimator.areAnimatorsEnabled() ? 220 : 0)
            .withEndAction(() -> startupCover.setVisibility(View.GONE)).start();
    };
    private final Runnable connectionTimeout = this::showConnectionRecovery;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SplashScreen.installSplashScreen(this).setOnExitAnimationListener(provider -> provider.remove());
        }
        registerPlugin(LinoLifePushBridgePlugin.class);
        registerPlugin(LinoLifeStartupPlugin.class);
        registerPlugin(LinoLifeTeammateQrPlugin.class);
        super.onCreate(savedInstanceState);
        if (bridge == null) return;
        CookieManager.getInstance().setAcceptCookie(true);
        bridge.getWebView().setWebChromeClient(new UploadWebChromeClient(bridge));
        bridge.setWebViewClient(new BridgeWebViewClient(bridge) {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                bridge.execute(() -> CookieManager.getInstance().flush());
            }
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) showConnectionRecovery();
            }
            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                // Preserve useful 4xx/permission pages instead of treating them as offline.
                if (response.getStatusCode() < 500) return;
                super.onReceivedHttpError(view, request, response);
                if (request.isForMainFrame() && response.getStatusCode() >= 500) showConnectionRecovery();
            }
        });
        showStartupCover();
    }

    boolean isAppPage() {
        if (bridge == null || bridge.getWebView().getUrl() == null) return false;
        Uri entry = Uri.parse(bridge.getServerUrl());
        Uri page = Uri.parse(bridge.getWebView().getUrl());
        String path = entry.getPath().replaceAll("/+$", "");
        return "https".equals(page.getScheme()) && entry.getHost().equals(page.getHost()) &&
            entry.getPort() == page.getPort() && (path.equals(page.getPath()) || page.getPath().startsWith(path + "/"));
    }

    boolean isRecoveryDocument() {
        return bridge != null && bridge.getErrorUrl() != null &&
            bridge.getErrorUrl().equals(bridge.getWebView().getUrl());
    }

    private void showStartupCover() {
        if (startupCover == null) {
            startupCover = new FrameLayout(this);
            startupCover.setBackgroundColor(android.graphics.Color.WHITE);
            startupCover.setClickable(true);
            startupCover.setTag("linolife-startup-cover");
            float density = getResources().getDisplayMetrics().density;
            startupLogo = new ImageView(this);
            startupLogo.setImageResource(R.drawable.splash_wordmark);
            startupLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            startupLogo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams logoPosition = new FrameLayout.LayoutParams(
                (int) (280 * density), (int) (49 * density), android.view.Gravity.CENTER);
            startupCover.addView(startupLogo, logoPosition);
            startupProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            startupProgress.setIndeterminate(true);
            startupProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.rgb(253, 46, 137)));
            startupProgress.setContentDescription("Loading Lino Life");
            FrameLayout.LayoutParams progressPosition = new FrameLayout.LayoutParams(
                (int) (120 * density), (int) (3 * density), android.view.Gravity.CENTER);
            progressPosition.topMargin = (int) (100 * density);
            startupCover.addView(startupProgress, progressPosition);
            recovery = new LinearLayout(this);
            recovery.setOrientation(LinearLayout.VERTICAL);
            recovery.setGravity(android.view.Gravity.CENTER);
            int padding = (int) (24 * getResources().getDisplayMetrics().density);
            recovery.setPadding(padding, padding, padding, padding);
            TextView message = new TextView(this);
            message.setText("Unable to connect. Your sign-in is kept on this device.");
            message.setTextColor(android.graphics.Color.BLACK);
            message.setGravity(android.view.Gravity.CENTER);
            Button retry = new Button(this);
            retry.setText("Try again");
            retry.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.rgb(253, 46, 137)));
            retry.setTextColor(android.graphics.Color.BLACK);
            retry.setOnClickListener(view -> retryStartup());
            recovery.addView(message);
            recovery.addView(retry);
            FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.CENTER);
            position.topMargin = (int) (170 * getResources().getDisplayMetrics().density);
            startupCover.addView(recovery, position);
            addContentView(startupCover, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        startupCover.animate().cancel();
        startupHandler.removeCallbacks(revealContent);
        startupReady = false;
        startupShownAt = SystemClock.elapsedRealtime();
        startupCover.setAlpha(1);
        startupCover.setVisibility(View.VISIBLE);
        recovery.setVisibility(View.GONE);
        boolean animate = ValueAnimator.areAnimatorsEnabled();
        startupLogo.animate().cancel();
        startupLogo.setAlpha(animate ? 0.35f : 1f);
        startupLogo.setScaleX(animate ? 0.94f : 1f);
        startupLogo.setScaleY(animate ? 0.94f : 1f);
        startupLogo.animate().alpha(1).scaleX(1).scaleY(1)
            .setInterpolator(new DecelerateInterpolator()).setDuration(animate ? 380 : 0).start();
        startupProgress.setVisibility(animate ? View.VISIBLE : View.GONE);
        startupHandler.removeCallbacks(connectionTimeout);
        startupHandler.postDelayed(connectionTimeout, 20000);
    }

    void finishStartup() {
        startupHandler.removeCallbacks(connectionTimeout);
        if (startupCover == null || startupReady) return;
        startupReady = true;
        long remaining = ValueAnimator.areAnimatorsEnabled()
            ? Math.max(0, 480 - (SystemClock.elapsedRealtime() - startupShownAt)) : 0;
        startupHandler.postDelayed(revealContent, remaining);
    }

    void showConnectionRecovery() {
        if (isFinishing() || isDestroyed()) return;
        if (startupCover == null) showStartupCover();
        startupHandler.removeCallbacks(connectionTimeout);
        startupHandler.removeCallbacks(revealContent);
        startupReady = false;
        startupCover.animate().cancel();
        startupCover.setAlpha(1);
        startupCover.setVisibility(View.VISIBLE);
        recovery.setVisibility(View.VISIBLE);
        startupProgress.setVisibility(View.GONE);
    }

    void retryStartup() {
        if (bridge == null) return;
        showStartupCover();
        // Only a safe GET to this surface's entry: never replay a payment POST.
        bridge.getWebView().stopLoading();
        bridge.getWebView().loadUrl(bridge.getServerUrl());
    }

    @Override
    public void onPause() {
        if (bridge != null) bridge.execute(() -> CookieManager.getInstance().flush());
        super.onPause();
    }

    @Override
    public void onDestroy() {
        startupHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
