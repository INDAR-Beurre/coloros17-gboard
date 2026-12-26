package dev.coloros17.gboard.extension.offline;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineRamblerTest {
    @Test public void onlyArm64ProcessesAtOrAboveTheNativeMinimumAreEligible() {
        String[] arm = {"arm64-v8a"};
        assertFalse(OfflineRambler.supported(27, true, arm));
        assertFalse(OfflineRambler.supported(34, false, arm));
        assertFalse(OfflineRambler.supported(34, true, new String[]{"x86_64"}));
        assertFalse(OfflineRambler.supported(34, true, null));
        assertTrue(OfflineRambler.supported(28, true, arm));
    }

    @Test public void brokenLibraryLeavesFactoryOnStockPath() {
        OfflineSpeechEngine.NativeLoader loader = new OfflineSpeechEngine.NativeLoader();
        assertFalse(loader.load(name -> { throw new UnsatisfiedLinkError(); }));
        assertFalse(loader.load(name -> fail("must not retry")));
        assertFalse(new OfflineSpeechEngine.NativeLoader().load(name -> { throw new SecurityException(); }));
    }

    @Test public void loadsBaselineOnlyOnce() {
        OfflineSpeechEngine.NativeLoader loader = new OfflineSpeechEngine.NativeLoader();
        assertTrue(loader.load(name -> assertEquals("coloros17_offline_v80", name)));
        assertTrue(loader.load(name -> fail("must not load twice")));
    }
}
