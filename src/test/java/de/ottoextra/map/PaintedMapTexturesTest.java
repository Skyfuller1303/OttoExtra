package de.ottoextra.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PaintedMapTexturesTest {
    @Test void allRowsAreUploadedOnceInBoundedChunks() {
        for (int width : new int[]{4000, 8000}) {
            int height = width * 3 / 5;
            int sent = 0;
            while (sent < height) {
                int rows = PaintedMapTextures.uploadRows(width, height - sent);
                assertTrue(rows > 0 && rows < height);
                assertTrue(rows * width * 4 <= 8 * 1024 * 1024);
                sent += rows;
            }
            assertEquals(height, sent);
        }
    }
}
