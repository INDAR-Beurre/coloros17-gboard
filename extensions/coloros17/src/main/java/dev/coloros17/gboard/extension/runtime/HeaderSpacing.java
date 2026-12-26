package dev.coloros17.gboard.extension.runtime;

/** Redistribute the normal toolbar's exact pixel budget when the light bar appears. */
final class HeaderSpacing {
    final int top, bottom;

    static int root(int original, float density) {
        return Math.max(original, Math.round(7f * density));
    }

    /** Height the fixed toolbar row needs on top of its own to hold the voice padding unsqueezed. */
    static int voiceGrowth(int rootTop, float density) {
        return root(rootTop, density) - rootTop;
    }

    HeaderSpacing(float density, int rootTop, int headerTop, int headerBottom, boolean voice) {
        int normalTop = Math.max(headerTop, Math.round(4.5f * density));
        int normalBottom = Math.max(headerBottom, Math.round(3.5f * density));
        int total = root(rootTop, density) + normalTop + normalBottom;
        // Keep any larger native padding, even when perfect symmetry is impossible.
        int centered = Math.max(rootTop + headerTop, Math.min((total + 1) / 2, total - headerBottom));
        top = voice ? centered - rootTop : normalTop;
        bottom = voice ? total - centered : normalBottom;
    }
}
