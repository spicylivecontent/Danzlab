package se.danslab;
final class RustCore {
    static { System.loadLibrary("danslab"); }
    static native int movement(int[] before, int[] after, int previous);
    static native int[] audio(byte[] waveform, long timeMs);
    static native void resetAudio();
    static native boolean category(String title, String style, String query);
    static native boolean visible(long durationMs, int minimumMinutes);
}
