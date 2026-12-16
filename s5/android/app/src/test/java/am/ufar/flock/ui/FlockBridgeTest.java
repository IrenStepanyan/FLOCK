package am.ufar.flock.ui;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class FlockBridgeTest {

    /** Records what the page asked for. */
    private static final class RecordingActions implements UiActions {
        final List<String> calls = new ArrayList<>();
        @Override public void onPageReady() { calls.add("ready"); }
        @Override public void onTrappedPressed() { calls.add("trapped"); }
        @Override public void onWheelchairChanged(boolean on) { calls.add("wheelchair=" + on); }
        @Override public void onZonePicked(int id) { calls.add("zone=" + id); }
    }

    private final RecordingActions actions = new RecordingActions();

    private FlockBridge bridge(boolean demo) { return new FlockBridge(actions, Runnable::run, demo); }

    @Test public void forwardsUserActions() {
        FlockBridge b = bridge(false);
        b.ready();
        b.trapped();
        b.setWheelchair(true);
        assertEquals(Arrays.asList("ready", "trapped", "wheelchair=true"), actions.calls);
    }

    @Test public void zonePickerOnlyWorksInDemoMode() {
        bridge(false).pickZone(8);
        assertEquals(0, actions.calls.size());
        bridge(true).pickZone(8);
        assertEquals(Arrays.asList("zone=8"), actions.calls);
    }

    @Test public void invalidZoneIdsFromThePageAreIgnored() {
        FlockBridge b = bridge(true);
        b.pickZone(-1);
        b.pickZone(70_000);
        assertEquals(0, actions.calls.size());
    }
}