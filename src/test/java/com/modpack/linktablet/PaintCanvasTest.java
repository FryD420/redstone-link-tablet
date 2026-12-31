package com.modpack.linktablet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaintCanvasTest {

    @Test
    void sixteenByNineFitsTheGuiBudget() {
        assertEquals(1, PaintCanvas.cellPx(400, 170, 320, 126));
    }

    @Test
    void smallCanvasesKeepTheSevenPixelCap() {
        assertEquals(7, PaintCanvas.cellPx(400, 170, 20, 14));
    }

    @Test
    void neverBelowOnePixel() {
        assertEquals(1, PaintCanvas.cellPx(100, 50, 320, 126));
    }
}
