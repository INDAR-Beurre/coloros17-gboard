package dev.coloros17.gboard.extension.blur;

/**
 * Pure window-coordinate geometry for seamless keyboard + navigation bar blur without
 * overlapping translucent sheets (which would otherwise double-composite into a dark seam).
 *
 * <p>Uses half-open vertical intervals in window coordinates:
 * <ul>
 *   <li>Keyboard panel: {@code [rootTop, rootBottom)}</li>
 *   <li>InputView padding strip: {@code [stripStart, stripEnd)}</li>
 *   <li>DecorView navigationBarBackground: {@code [barTop, barBottom)}</li>
 * </ul>
 */
public final class NavStripGeometry {
    /** Result of a non-overlapping padding strip interval in window Y coordinates. */
    public static final class Interval {
        public final int start;
        public final int end;

        public Interval(int start, int end) {
            this.start = start;
            this.end = end;
        }

        public int height() {
            return end - start;
        }
    }

    private NavStripGeometry() {
    }

    /**
     * Computes the non-overlapping window-Y interval for the InputView bottom padding strip.
     *
     * @param rootBottom window Y of keyboard root bottom edge
     * @param padStart   window Y of InputView padding top edge ({@code inputY + inputH - padBottom})
     * @param padEnd     window Y of InputView padding bottom edge ({@code inputY + inputH})
     * @param barPresent whether a visible bottom DecorView {@code navigationBarBackground} exists
     * @param barTop     window Y of the DecorView bar top edge (ignored if {@code !barPresent})
     * @param join       whether docked seamless navigation joining is active
     * @return non-empty half-open interval {@code [stripStart, stripEnd)}, or {@code null} if no padding strip should be drawn
     */
    public static Interval computePaddingStrip(
            int rootBottom,
            int padStart,
            int padEnd,
            boolean barPresent,
            int barTop,
            boolean join) {
        if (!join || padEnd <= padStart) {
            return null;
        }
        int stripStart = Math.max(rootBottom, padStart);
        int stripEnd = barPresent ? Math.min(padEnd, barTop) : padEnd;
        if (stripEnd <= stripStart) {
            return null;
        }
        return new Interval(stripStart, stripEnd);
    }

    /**
     * Computes the total vertical extension below {@code rootBottom} spanned by the joined
     * padding and/or DecorView bar, in pixels (always {@code >= 0}).
     */
    public static int computeUnderExtension(
            int rootBottom,
            boolean padPresent,
            int padEnd,
            boolean barPresent,
            int barBottom,
            boolean join) {
        if (!join) return 0;
        int deepest = rootBottom;
        if (padPresent) deepest = Math.max(deepest, padEnd);
        if (barPresent) deepest = Math.max(deepest, barBottom);
        return Math.max(0, deepest - rootBottom);
    }
}
