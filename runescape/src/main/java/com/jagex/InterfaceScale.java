package com.jagex;

/** One resizable layout and the native GL drawable it is rasterized into. */
public final class InterfaceScale {
    public final int width;
    public final int height;
    public final int logicalWidth;
    public final int logicalHeight;

    InterfaceScale(int width, int height, int percent) {
        this.width = width;
        this.height = height;
        long size = StretchedMode.resizableSize(width, height, percent / 100.0);
        logicalWidth = (int) (size >>> 32);
        logicalHeight = (int) size;
    }

    public int physicalX(int logicalEdge) {
        return physicalEdge(logicalEdge, width, logicalWidth);
    }

    public int physicalY(int logicalEdge) {
        return physicalEdge(logicalEdge, height, logicalHeight);
    }

    int mouseX(int x) {
        return logicalPixel(x, width, logicalWidth);
    }

    int mouseY(int y) {
        return logicalPixel(y, height, logicalHeight);
    }

    // Both directions use pixel centres. A scissor edge and the corresponding
    // widget hit box assign the same physical pixel to the same side of the edge.
    private static int physicalEdge(int edge, int physicalSize, int logicalSize) {
        return (int) Math.ceil(edge * (double) physicalSize / logicalSize - 0.5);
    }

    private static int logicalPixel(int pixel, int physicalSize, int logicalSize) {
        return (int) Math.floor((pixel + 0.5) * logicalSize / physicalSize);
    }
}
