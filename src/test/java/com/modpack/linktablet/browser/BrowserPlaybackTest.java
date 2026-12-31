package com.modpack.linktablet.browser;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrowserPlaybackTest {

    @Test
    void pausedPositionStaysPut() {
        assertEquals(5000, new BrowserPlayback(false, 5000, 0).positionAt(99_999));
    }

    @Test
    void playingPositionAdvancesWithTheClock() {
        assertEquals(8000, new BrowserPlayback(true, 5000, 1000).positionAt(4000));
    }

    @Test
    void pauseFreezesAtTheCurrentMoment() {
        assertEquals(new BrowserPlayback(false, 2500, 3500), BrowserPlayback.IDLE.play(1000).pause(3500));
    }

    @Test
    void seekKeepsPlayState() {
        assertEquals(new BrowserPlayback(true, 60_000, 10), new BrowserPlayback(true, 0, 0).seek(60_000, 10));
    }

    @Test
    void seekClampsToTheDay() {
        assertEquals(0, BrowserPlayback.IDLE.seek(-5, 0).positionMs());
        assertEquals(BrowserPlayback.MAX_POSITION_MS, BrowserPlayback.IDLE.seek(Long.MAX_VALUE, 0).positionMs());
    }

    @Test
    void lateJoinerReadsTheCurrentMoment() {
        var tag = new CompoundTag();
        new BrowserPlayback(true, 0, 1000).save(tag, 31_000);
        assertEquals(32_000, BrowserPlayback.load(tag, 500).positionAt(2500));
    }

    @Test
    void serializationNeverCarriesAnchors() {
        var tag = new CompoundTag();
        new BrowserPlayback(true, 7, 3).save(tag, 9);
        assertEquals(Set.of("playing", "pos_ms"), tag.getAllKeys());
    }
}
