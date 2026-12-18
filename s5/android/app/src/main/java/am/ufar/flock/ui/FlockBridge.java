package am.ufar.flock.ui;

import android.webkit.JavascriptInterface;

import java.util.concurrent.Executor;

/**
 * The ONLY object the web page can call (exposed to JavaScript as {@code window.FlockBridge}).
 *
 * <p>Security: the surface is minimal (4 methods), every argument is validated, and nothing
 * returns data to the page. Calls arrive on a WebView background thread, so they are handed
 * to the main thread via {@code mainThread} before touching app state.
 */
public final class FlockBridge {
    static final int MAX_ZONE_ID = 0xFFFF;

    private final UiActions actions;
    private final Executor mainThread;
    private final boolean demoMode;

    /** @param demoMode allow the manual zone picker (debug builds / live demo only) */
    public FlockBridge(UiActions actions, Executor mainThread, boolean demoMode) {
        if (actions == null || mainThread == null) throw new IllegalArgumentException("null argument");
        this.actions = actions;
        this.mainThread = mainThread;
        this.demoMode = demoMode;
    }

    @JavascriptInterface
    public void ready() { mainThread.execute(actions::onPageReady); }

    @JavascriptInterface
    public void trapped() { mainThread.execute(actions::onTrappedPressed); }

    @JavascriptInterface
    public void setWheelchair(boolean on) { mainThread.execute(() -> actions.onWheelchairChanged(on)); }

    @JavascriptInterface
    public void pickZone(int zoneId) {
        if (!demoMode || zoneId < 0 || zoneId > MAX_ZONE_ID) return;   // ignore, never trust the page
        mainThread.execute(() -> actions.onZonePicked(zoneId));
    }
}