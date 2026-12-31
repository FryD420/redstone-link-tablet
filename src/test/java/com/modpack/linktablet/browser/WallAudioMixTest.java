package com.modpack.linktablet.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WallAudioMixTest {

    @Test
    void fullVolumeAtTheWall() {
        assertEquals(1.0, WallAudioMix.mix(0, 0, 1f, 1f, false, true).gain(), 1e-9);
    }

    @Test
    void halfwayIsHalf() {
        assertEquals(0.5, WallAudioMix.mix(24, 0, 1f, 1f, false, true).gain(), 1e-9);
    }

    @Test
    void silentAtAndBeyondTheCutoff() {
        assertEquals(0.0, WallAudioMix.mix(48, 0, 1f, 1f, false, true).gain(), 1e-9);
        assertEquals(0.0, WallAudioMix.mix(60, 0, 1f, 1f, false, true).gain(), 1e-9);
    }

    @Test
    void followsBothVolumeSliders() {
        assertEquals(0.25, WallAudioMix.mix(0, 0, 0.5f, 0.5f, false, true).gain(), 1e-9);
    }

    @Test
    void pauseMenuSilences() {
        assertEquals(0.0, WallAudioMix.mix(0, 0, 1f, 1f, true, true).gain(), 1e-9);
    }

    @Test
    void panFollowsTheWallSide() {
        assertEquals(0.8, WallAudioMix.mix(10, 1.0, 1f, 1f, false, true).pan(), 1e-9);
        assertEquals(-0.8, WallAudioMix.mix(10, -1.0, 1f, 1f, false, true).pan(), 1e-9);
        assertEquals(0.8, WallAudioMix.mix(10, 2.0, 1f, 1f, false, true).pan(), 1e-9);
    }

    @Test
    void panDisabledStaysCentred() {
        assertEquals(0.0, WallAudioMix.mix(10, 1.0, 1f, 1f, false, false).pan(), 1e-9);
    }

    @Test
    void stateJsonCarriesTheMix() {
        assertEquals("{\"sx\":0,\"sy\":0,\"gain\":0.5,\"pan\":-0.8}", new WallSync.SyncState(0, 0, 0.5, -0.8, null).toJson());
    }
}
