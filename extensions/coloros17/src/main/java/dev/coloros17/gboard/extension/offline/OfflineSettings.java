package dev.coloros17.gboard.extension.offline;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Switch;
import dev.coloros17.gboard.extension.theme.CouiTypefaceLoader;
import static dev.coloros17.gboard.extension.theme.Spacing.*;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.concurrent.CancellationException;

import javax.net.ssl.HttpsURLConnection;

/** The download belongs to the process. Rotating or leaving Settings detaches the progress UI. */
public final class OfflineSettings {
    private static final int PICK_PACK = 0x4717;
    private static volatile Thread installing;
    private static volatile String message;
    private static volatile int percent;
    private final Activity activity;
    private final File directory;
    private final TextView status, compact, accurate, remove, action;
    private final Switch prefer;
    private final ProgressBar progress;
    private final int primary, accent;
    private final Runnable refresh = this::refresh;

    public static String summary(Context context) {
        File dir = OfflineRambler.directory(context);
        SpeechPack pack = SpeechPack.installed(dir);
        if (pack == null) {
            return "Download offline pack (EN/DE/FR) · Rambler options";
        }
        boolean local = OfflineRambler.preferLocal(dir).exists();
        return pack.label + (local ? " · On-device preferred" : " · Ready offline");
    }

    public OfflineSettings(Activity activity, LinearLayout card, boolean dark, int accent) {
        this.activity = activity;
        directory = OfflineRambler.directory(activity);
        this.accent = dark ? 0xff5e9bff : 0xff2965db;
        android.graphics.drawable.GradientDrawable divider = new android.graphics.drawable.GradientDrawable();
        divider.setColor(dark ? 0x20ffffff : 0x14101420);
        divider.setSize(-1, Math.max(1, dp(1) / 2));
        card.setDividerDrawable(divider);
        card.setDividerPadding(dp(INSET));
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        primary = dark ? 0xfff2f4f8 : 0xff181b22;
        int secondary = dark ? 0xffa4abbc : 0xff505666;
        status = row(card, secondary, null);
        status.setTextSize(14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        LinearLayout.LayoutParams track = new LinearLayout.LayoutParams(-1, dp(SMALL));
        track.setMargins(dp(INSET), 0, dp(INSET), 0);
        card.addView(progress, track);
        compact = row(card, primary, v -> confirm(SpeechPack.COMPACT));
        accurate = row(card, primary, v -> confirm(SpeechPack.ACCURATE));
        prefer = new Switch(activity);
        prefer.setText("Prefer on-device even when online");
        prefer.setSwitchPadding(dp(MEDIUM));
        configureRow(card, prefer, primary);
        prefer.setOnClickListener(v -> {
            File flag = OfflineRambler.preferLocal(directory);
            try {
                if (flag.exists()) Files.delete(flag.toPath());
                else Files.createFile(flag.toPath());
                message = null;
            } catch (IOException e) {
                message = "Could not save your preference.";
            }
            refresh();
        });
        remove = row(card, dark ? 0xffff6b6b : 0xffc93538, v -> new AlertDialog.Builder(activity)
                .setMessage("Remove the offline speech pack from this device?")
                .setNegativeButton("Cancel", null).setPositiveButton("Remove", (d, i) -> remove()).show());
        action = row(card, secondary, v -> {
            Thread pending = installing;
            if (pending != null) {
                pending.interrupt();
                message = "Cancelling…";
            } else {
                Intent file = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*");
                try {
                    activity.startActivityForResult(file, PICK_PACK);
                } catch (android.content.ActivityNotFoundException e) {
                    message = "No file picker available.";
                }
            }
            refresh();
        });
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { refresh(); }
            @Override public void onViewDetachedFromWindow(View v) { status.removeCallbacks(refresh); }
        });
        refresh();
    }

    private TextView row(LinearLayout parent, int color, View.OnClickListener click) {
        TextView text = new TextView(activity);
        configureRow(parent, text, color);
        if (click != null) {
            text.setOnClickListener(click);
            text.setFocusable(true);
        }
        return text;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private void configureRow(LinearLayout parent, TextView text, int color) {
        text.setTypeface(CouiTypefaceLoader.getKeyTypeface());
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        text.setPaddingRelative(dp(INSET), dp(SMALL), dp(INSET), dp(SMALL));
        text.setMinHeight(dp(TARGET));
        text.setTextColor(color);
        parent.addView(text, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void bindPack(TextView row, SpeechPack pack, SpeechPack installed, boolean busy) {
        boolean selected = installed == pack;
        row.setVisibility(busy ? View.GONE : View.VISIBLE);
        if (busy) return;
        row.setText(pack.label + (selected ? "   ✓" : ""));
        row.setContentDescription((selected ? "Installed, " : "Download ") + pack.label);
        row.setSelected(selected);
        row.setClickable(!selected);
        row.setFocusable(!selected);
        row.setTextColor(selected ? accent : primary);
    }

    private void refresh() {
        status.removeCallbacks(refresh);
        SpeechPack pack = SpeechPack.installed(directory);
        boolean local = OfflineRambler.preferLocal(directory).exists();
        boolean busy = installing != null;
        String state = pack == null ? "Choose a pack for English, German and French."
                : local ? "On-device dictation is preferred." : "Ready for offline dictation.";
        String notice = message;
        status.setText(notice == null ? state : notice + (busy ? "  " + percent + "%" : ""));
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        progress.setProgress(percent);
        bindPack(compact, SpeechPack.COMPACT, pack, busy);
        bindPack(accurate, SpeechPack.ACCURATE, pack, busy);
        prefer.setVisibility(pack == null || busy ? View.GONE : View.VISIBLE);
        prefer.setChecked(local);
        remove.setVisibility(prefer.getVisibility());
        remove.setText("Remove speech pack");
        action.setText(busy ? "Cancel" : "Import from file");
        if (busy && status.isAttachedToWindow()) status.postDelayed(refresh, 400);
    }

    private void confirm(SpeechPack pack) {
        new AlertDialog.Builder(activity).setTitle(pack.label)
                .setMessage("Download QVAC TranscribePsy2 from Hugging Face? This replaces any existing pack after verification. Mobile data charges may apply.")
                .setNegativeButton("Cancel", null).setPositiveButton("Download", (d, i) -> start(pack, null)).show();
    }

    public void onActivityResult(int request, int result, Intent data) {
        if (request != PICK_PACK || result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new AlertDialog.Builder(activity).setTitle("Which pack did you download?")
                .setItems(new String[]{SpeechPack.COMPACT.label, SpeechPack.ACCURATE.label},
                        (d, i) -> start(SpeechPack.values()[i], uri)).show();
    }

    private void remove() {
        if (installing != null) return;
        OfflineSpeechEngine.unload();
        try {
            for (SpeechPack pack : SpeechPack.values()) Files.deleteIfExists(pack.file(directory).toPath());
            Files.deleteIfExists(OfflineRambler.preferLocal(directory).toPath());
            message = null;
        } catch (IOException e) {
            message = "Could not remove the speech pack.";
        }
        refresh();
    }

    private void start(SpeechPack pack, Uri uri) {
        if (installing != null) return;
        message = uri == null ? "Downloading…" : "Verifying file…";
        percent = 0;
        Context app = activity.getApplicationContext();
        installing = new Thread(() -> install(app, pack, uri), "Rambler model install");
        installing.start();
        refresh();
    }

    private static void install(Context app, SpeechPack pack, Uri uri) {
        HttpsURLConnection connection = null;
        try {
            if (uri == null) {
                connection = (HttpsURLConnection) pack.url().openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setUseCaches(false);
                if (connection.getResponseCode() != 200) throw new IOException("Download failed");
            }
            try (InputStream in = uri == null ? connection.getInputStream() : app.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot read model");
                pack.install(OfflineRambler.directory(app), in, value -> percent = value);
            }
            OfflineSpeechEngine.unload();
            message = null;
        } catch (CancellationException cancelled) {
            message = "Installation cancelled.";
        } catch (IOException | RuntimeException failed) {
            message = Thread.currentThread().isInterrupted() ? "Installation cancelled." : uri == null
                    ? "Download failed. Check storage and connection or import the verified file."
                    : "Import failed. Check storage and select the matching TranscribePsy2 file.";
        } finally {
            if (connection != null) connection.disconnect();
            installing = null;
        }
    }
}
