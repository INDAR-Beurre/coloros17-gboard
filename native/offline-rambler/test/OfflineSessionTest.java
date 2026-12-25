package dev.coloros17.gboard.extension.offline;

import java.io.*;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Desktop JNI integration test. Args: verified GGUF and three 16 kHz mono PCM16LE files. */
public final class OfflineSessionTest implements RamblerHost {
    final CompletableFuture<String> output = new CompletableFuture<>();
    final AtomicInteger starts = new AtomicInteger();
    int max;
    Runnable cancel;

    @Override public void onCancelled(Object result, Runnable callback, Executor executor) {
        cancel = () -> executor.execute(callback);
    }
    @Override public void onTranscript(Object result, String text) { output.complete(text); }
    @Override public void onFailure(Object result, Throwable failure) { output.completeExceptionally(failure); }
    @Override public CharSequence precedingText() { return ""; }
    @Override public void onAudioLevel(int level) { max = Math.max(max, level); }
    @Override public void onSpeechStarted() { starts.incrementAndGet(); }

    private static byte[] noise(double volume) {
        java.util.Random random = new java.util.Random(7);
        byte[] pcm = new byte[5 * 32000];
        for (int i = 0; i < pcm.length; i += 2) {
            int value = (int) Math.max(-32768, Math.min(32767, random.nextGaussian() * volume * 32768));
            pcm[i] = (byte) value;
            pcm[i + 1] = (byte) (value >> 8);
        }
        return pcm;
    }

    public static void main(String[] args) throws Exception {
        File source = new File(args[0]);
        File dir = Files.createTempDirectory("rambler-test").toFile();
        SpeechPack pack = source.length() == SpeechPack.COMPACT.size ? SpeechPack.COMPACT : SpeechPack.ACCURATE;
        File model = pack.file(dir);
        try {
            try (InputStream in = new FileInputStream(source)) {
                pack.install(dir, in, n -> {});
            }
            try {
                pack.install(dir, new ByteArrayInputStream(new byte[32]), n -> {});
                throw new AssertionError("Accepted a truncated file");
            } catch (IOException expected) {
                if (SpeechPack.installed(dir) != pack) throw new AssertionError("Lost verified pack");
            }
            String[] words = {"", "möglich", "bureau", "feathers"};
            for (int i = 1; i <= 3; i++) {
                OfflineSessionTest host = new OfflineSessionTest();
                long start = System.nanoTime();
                new OfflineSession(model, new FileInputStream(args[i]), Locale.ROOT, host, host).start();
                String text = host.output.get(45, TimeUnit.SECONDS);
                System.out.println((System.nanoTime() - start) / 1000000 + " ms | " + text);
                if (host.starts.get() != 1 || host.max < 1 || !text.contains(words[i])) {
                    throw new AssertionError("Missing audio event or wrong transcript");
                }
            }
            OfflineSessionTest quiet = new OfflineSessionTest();
            new OfflineSession(model, new ByteArrayInputStream(new byte[64000]), Locale.ROOT, quiet, quiet).start();
            try {
                quiet.output.get(5, TimeUnit.SECONDS);
                throw new AssertionError("Inserted text during silence");
            } catch (ExecutionException expected) {
                if (quiet.starts.get() != 0 || !(expected.getCause() instanceof IOException)) throw expected;
            }
            for (double volume : new double[] {0.0006, 0.004, 0.03}) {
                OfflineSessionTest noise = new OfflineSessionTest();
                new OfflineSession(model, new ByteArrayInputStream(noise(volume)), Locale.ROOT, noise, noise).start();
                try {
                    throw new AssertionError("Inserted text for noise: " + noise.output.get(45, TimeUnit.SECONDS));
                } catch (ExecutionException expected) {
                    if (!(expected.getCause() instanceof IOException)) throw expected;
                }
            }
            OfflineSessionTest stopped = new OfflineSessionTest();
            CountDownLatch done = new CountDownLatch(1);
            InputStream input = new FileInputStream(args[1]) {
                @Override public void close() throws IOException { super.close(); done.countDown(); }
            };
            new OfflineSession(model, input, Locale.GERMAN, stopped, stopped).start();
            if (!done.await(5, TimeUnit.SECONDS)) throw new AssertionError("Stream not closed");
            stopped.cancel.run();
            OfflineSpeechEngine.submit(model, new java.util.concurrent.atomic.AtomicBoolean(), null, 0).get();
            if (stopped.output.isDone()) throw new AssertionError("Delivered cancelled result");
            System.out.println("PASS: pack integrity, speech start and levels, 3 languages, silence, noise, cancellation");
        } finally {
            OfflineSpeechEngine.unload();
            Files.deleteIfExists(model.toPath());
            Files.delete(dir.toPath());
        }
    }
}
