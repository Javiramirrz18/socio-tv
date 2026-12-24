package tv.socio.launcher;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.function.BiConsumer;

/** Ajustes rápidos: panel que entra por la derecha. */
final class Panel extends ScrollView {
    private final Activity activity;
    private final AudioManager audio;
    private final LinearLayout column;
    private Tile wifi;
    private TextView volume;
    private ProgressBar volumeBar;
    private String network = "";

    Panel(Activity activity, BiConsumer<Intent, String> open, Runnable saver) {
        super(activity);
        this.activity = activity;
        audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        setVisibility(GONE);
        setBackground(round(0xF5161C28, 24));
        setElevation(dp(24));
        column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(18), dp(18), dp(18), dp(18));
        addView(column);

        title("Ajustes rápidos", 18, Color.WHITE);

        LinearLayout row = row();
        wifi = tile(row, "Wi-Fi", () -> open.accept(new Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi"));
        tile(row, "Bluetooth", () -> open.accept(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth"));

        addVolume();
        addInputs(open);

        title("Sistema", 12, 0xFFAAB4C5);
        row = row();
        tile(row, "Protector", saver);
        tile(row, "Ajustes", () -> open.accept(new Intent(Settings.ACTION_SETTINGS), "Ajustes"));
    }

    boolean isOpen() {
        return getVisibility() == VISIBLE;
    }

    void open() {
        updateVolume();
        setVisibility(VISIBLE);
        setTranslationX(dp(320));
        animate().translationX(0).setDuration(300).setListener(null).start();
        wifi.requestFocus();
    }

    void close() {
        animate().cancel();
        setVisibility(GONE);
    }

    void setNetwork(String state) {
        network = state;
        wifi.setText("Wi-Fi\n" + network);
    }

    private void addVolume() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), dp(10));
        box.setFocusable(true);
        box.setBackground(round(0xFF2B3446, 14));
        volume = new TextView(activity);
        volume.setTextColor(Color.WHITE);
        volume.setTextSize(13);
        box.addView(volume);
        volumeBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        volumeBar.setMax(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        box.addView(volumeBar, new LinearLayout.LayoutParams(-1, dp(14)));
        box.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable d = round(0xFF2B3446, 14);
            if (focused) d.setStroke(dp(3), Color.WHITE);
            box.setBackground(d);
        });
        box.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, code == KeyEvent.KEYCODE_DPAD_RIGHT
                        ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                updateVolume();
            }
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(4), dp(8), dp(4), dp(4));
        column.addView(box, lp);
    }

    private void updateVolume() {
        int level = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        volume.setText("Volumen  " + level + "   ◀ ▶");
        volumeBar.setProgress(level);
    }

    private void addInputs(BiConsumer<Intent, String> open) {
        TvInputManager manager = (TvInputManager) activity.getSystemService(Context.TV_INPUT_SERVICE);
        if (manager == null) return;
        title("Entradas", 12, 0xFFAAB4C5);
        LinearLayout[] row = {null};
        int[] count = {0};
        boolean tuner = false;
        for (TvInputInfo info : manager.getTvInputList()) {
            if (info.isPassthroughInput()) {
                CharSequence custom = info.loadCustomLabel(activity);
                String label = (custom != null && custom.length() > 0 ? custom : info.loadLabel(activity)).toString();
                Uri uri = TvContract.buildChannelUriForPassthroughInput(info.getId());
                if (count[0]++ % 2 == 0) row[0] = row();
                tile(row[0], label, () -> open.accept(new Intent(Intent.ACTION_VIEW, uri), label));
            } else if (info.getType() == TvInputInfo.TYPE_TUNER) {
                tuner = true;
            }
        }
        if (tuner) {
            if (count[0] % 2 == 0) row[0] = row();
            tile(row[0], "Televisión", () -> open.accept(
                    new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI), "Televisión"));
        }
    }

    private void title(String s, int size, int color) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(dp(4), dp(6), 0, dp(4));
        column.addView(t);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setBaselineAligned(false); // si no, el botón de dos líneas queda corrido
        column.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private Tile tile(LinearLayout row, String label, Runnable action) {
        Tile t = new Tile(label);
        t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(128), dp(48));
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(t, lp);
        return t;
    }

    private final class Tile extends TextView {
        Tile(String label) {
            super(Panel.this.getContext());
            setText(label);
            setTextSize(13);
            setGravity(Gravity.CENTER);
            setFocusable(true);
            setClickable(true);
            paint(false);
            setOnFocusChangeListener((v, focused) -> paint(focused));
        }

        private void paint(boolean focused) {
            setBackground(round(focused ? 0xFFFFFFFF : 0xFF2B3446, 14));
            setTextColor(focused ? 0xFF111827 : Color.WHITE);
        }
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
