package dev.coloros17.gboard.extension.offline;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;

import java.io.File;
import java.io.InputStream;
import java.util.Locale;

/** Called by the patched SpeechRecognitionFactory only for a Rambler voice session. */
public final class OfflineRambler {
    private OfflineRambler() {}

    static File directory(Context context) {
        return new File(context.getNoBackupFilesDir(), "offline-rambler");
    }

    static File preferLocal(File dir) {
        return new File(dir, "prefer-local");
    }

    static boolean supported(int sdk, boolean process64, String[] abis) {
        if (sdk < 28 || !process64 || abis == null) return false;
        for (String abi : abis) if ("arm64-v8a".equals(abi)) return true;
        return false;
    }

    public static boolean available(Context context) {
        try {
            return supported(Build.VERSION.SDK_INT, android.os.Process.is64Bit(), Build.SUPPORTED_64_BIT_ABIS)
                    && SpeechPack.installed(directory(context)) != null && OfflineSpeechEngine.ready();
        } catch (RuntimeException | LinkageError locked) {
            return false;
        }
    }

    public static boolean useLocal(Context context) {
        if (!available(context)) return false;
        try {
            if (preferLocal(directory(context)).exists()) return true;
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            if (cm == null || context.checkSelfPermission(android.Manifest.permission.ACCESS_NETWORK_STATE)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) return true;
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    public static boolean begin(Context context, InputStream audio, Locale locale,
                                RamblerHost host, Object result) {
        try {
            if (!available(context)) return false;
            File dir = directory(context);
            SpeechPack pack = SpeechPack.installed(dir);
            if (pack == null) return false;
            new OfflineSession(pack.file(dir), audio, locale, host, result).start();
            return true;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }
}
