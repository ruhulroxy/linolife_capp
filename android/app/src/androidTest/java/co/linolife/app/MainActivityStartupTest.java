package co.linolife.app;

import static org.junit.Assert.*;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 31)
public class MainActivityStartupTest {
    @Test
    public void systemSplashHandsOffToTheCapacitorActivity() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            assertBridgeReady(scenario);
            scenario.recreate();
            assertBridgeReady(scenario);
        }
    }

    private void assertBridgeReady(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(activity -> {
            assertFalse(activity.isFinishing());
            assertNotNull(activity.getBridge());
            assertNotNull(activity.getBridge().getWebView());
            assertTrue(activity.getBridge().getWebView().getSettings().getJavaScriptEnabled());
            assertTrue(android.webkit.CookieManager.getInstance().acceptCookie());
        });
    }

    @Test
    public void startupLogoAndProgressFollowTheSystemIconCenter() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                android.widget.FrameLayout cover = activity.findViewById(android.R.id.content)
                    .findViewWithTag("linolife-startup-cover");
                android.view.View logo = cover.findViewWithTag("linolife-startup-logo");
                android.view.View progress = cover.findViewWithTag("linolife-startup-progress");
                // Use a frame with a different size and screen position, as on an inset splash window.
                android.view.View reference = new android.view.View(activity);
                cover.addView(reference, new android.widget.FrameLayout.LayoutParams(80, 72));
                reference.layout(40, 100, 120, 172);
                try {
                    assertTrue(logo.getWidth() > 0);
                    activity.alignStartupToSplashIcon(reference);
                    int[] actual = new int[2];
                    int[] expected = new int[2];
                    logo.getLocationOnScreen(actual);
                    reference.getLocationOnScreen(expected);
                    assertEquals(expected[0] + reference.getWidth() / 2f, actual[0] + logo.getWidth() / 2f, 1f);
                    assertEquals(expected[1] + reference.getHeight() / 2f, actual[1] + logo.getHeight() / 2f, 1f);
                    assertEquals(logo.getTranslationX(), progress.getTranslationX(), 0f);
                    assertEquals(logo.getTranslationY(), progress.getTranslationY(), 0f);
                } finally {
                    cover.removeView(reference);
                }
            });
        }
    }

    @Test
    public void connectionRecoveryPreservesTheBridgeAndRetriesOnlyTheAppEntry() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                activity.showConnectionRecovery();
                android.view.View cover = activity.findViewById(android.R.id.content).findViewWithTag("linolife-startup-cover");
                assertNotNull(cover);
                assertEquals(android.view.View.VISIBLE, cover.getVisibility());
                activity.retryStartup();
                assertNotNull(activity.getBridge().getWebView());
                assertEquals(android.view.View.VISIBLE, cover.getVisibility());
            });
        }
    }
}
