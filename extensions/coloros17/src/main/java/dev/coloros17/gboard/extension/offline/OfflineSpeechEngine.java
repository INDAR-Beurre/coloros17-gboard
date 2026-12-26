package dev.coloros17.gboard.extension.offline;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Serialize all inference and handle destruction. Only cancellation may run concurrently. */
final class OfflineSpeechEngine {
    private static final ScheduledThreadPoolExecutor WORKER = new ScheduledThreadPoolExecutor(1, r -> {
        Thread t = new Thread(r, "Rambler inference");
        t.setDaemon(true);
        return t;
    });
    private static final Object LOCK = new Object();
    private static final NativeLoader LIBRARY = new NativeLoader();
    private static File current;
    private static long handle;
    private static AtomicBoolean owner;
    private static Future<?> release;

    private OfflineSpeechEngine() {}

    // Check the library before the factory commits to a local session.
    static boolean ready() {
        return LIBRARY.load(System::loadLibrary);
    }

    static final class NativeLoader {
        private Boolean loaded;

        synchronized boolean load(java.util.function.Consumer<String> loader) {
            if (loaded != null) return loaded;
            try {
                loader.accept("coloros17_offline_v80");
                loaded = true;
            } catch (LinkageError | RuntimeException failure) {
                loaded = false;
            }
            return loaded;
        }
    }

    private static void open(File file) {
        if (handle != 0 && file.equals(current)) return;
        close();
        if (!ready()) throw new IllegalStateException("Offline speech unavailable");
        int cores = Runtime.getRuntime().availableProcessors();
        handle = nativeOpen(file.getAbsolutePath(), Math.min(4, Math.max(1, cores - 1)));
        if (handle == 0) throw new IllegalStateException("Cannot load speech model");
        current = file;
    }

    private static void close() {
        synchronized (LOCK) {
            if (handle != 0) nativeClose(handle);
            handle = 0;
            current = null;
        }
    }

    static void unload() {
        WORKER.execute(OfflineSpeechEngine::close);
    }

    static void cancel(AtomicBoolean flag) {
        synchronized (LOCK) {
            flag.set(true);
            if (owner == flag) nativeCancel(handle);
        }
    }

    // A null buffer preloads the model during speech, without blocking the microphone thread.
    static Future<String> submit(File file, AtomicBoolean flag, float[] buffer, int count) {
        return WORKER.submit(() -> {
            if (flag.get()) throw new CancellationException();
            if (release != null) release.cancel(false);
            try {
                open(file);
                if (buffer == null) return "";
                synchronized (LOCK) {
                    if (flag.get()) throw new CancellationException();
                    owner = flag;
                }
                byte[] utf8 = nativeTranscribe(handle, buffer, count);
                return new String(utf8, StandardCharsets.UTF_8).trim();
            } finally {
                synchronized (LOCK) { owner = null; }
                release = WORKER.schedule(OfflineSpeechEngine::close, 45, TimeUnit.SECONDS);
            }
        });
    }

    private static native long nativeOpen(String path, int threads);
    private static native byte[] nativeTranscribe(long handle, float[] audio, int length);
    private static native void nativeCancel(long handle);
    private static native void nativeClose(long handle);
}
