package tv.socio.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    /** Barra inicial; después se ordena con el control (mantener OK). */
    private static final String DEFAULT_DOCK = "com.google.android.youtube.tv,"
            + "com.amazon.amazonvideo.livingroom,com.netflix.ninja,"
            + "com.disney.disneyplus,com.spotify.tv.android";

    private Background background;
    private View glow;
    private LinearLayout dock;
    private ScrollView drawer;
    private GridLayout grid;
    private View lastFocused;
    private TextView greeting, weatherChip, networkChip;
    private SharedPreferences prefs;
    private ConnectivityManager.NetworkCallback networkCallback;
    private Panel panel;
    private View dockArea, statusArea;
    private boolean saving;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateGreeting();
            updateWeather();
            greeting.postDelayed(this, 60000);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("socio", MODE_PRIVATE);
        FrameLayout root = new FrameLayout(this);
        background = new Background(this);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        glow = new View(this);
        glow.setAlpha(0.7f);
        root.addView(glow, new FrameLayout.LayoutParams(-1, dp(170), Gravity.BOTTOM));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        greeting = text("", 20);
        greeting.setShadowLayer(8, 0, 2, 0x80000000);
        header.addView(greeting);
        TextClock clock = clock("H:mm", "h:mm", 64);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        header.addView(clock);
        header.addView(clock("EEEE, d 'de' MMMM", "EEEE, d 'de' MMMM", 18));
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        hp.setMargins(dp(48), dp(28), 0, 0);
        root.addView(header, hp);

        LinearLayout status = new LinearLayout(this);
        weatherChip = chip(v -> askCity());
        networkChip = chip(v -> openPanel());
        status.addView(weatherChip);
        status.addView(networkChip);
        FrameLayout.LayoutParams stp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        stp.setMargins(0, dp(32), dp(38), 0);
        root.addView(status, stp);

        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipChildren(false);
        scroller.setClipToPadding(false);
        dock = new LinearLayout(this);
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        dock.setPadding(dp(10), dp(12), dp(10), dp(6));
        GradientDrawable glass = round(0x30FFFFFF, 24);
        glass.setStroke(dp(1), 0x40FFFFFF);
        dock.setBackground(glass);
        scroller.addView(dock);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sp.setMargins(dp(24), 0, dp(24), dp(24));
        root.addView(scroller, sp);

        drawer = new ScrollView(this);
        drawer.setBackgroundColor(0xF20B0F16);
        drawer.setClipToPadding(false);
        drawer.setPadding(dp(40), dp(40), dp(40), dp(40));
        drawer.setVisibility(View.GONE);
        grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(18), 0, dp(18));
        drawer.addView(grid, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));

        dockArea = scroller;
        statusArea = status;
        panel = new Panel(this, this::open, this::showSaver);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(dp(308), -1, Gravity.END);
        pp.setMargins(0, dp(12), dp(12), dp(12));
        root.addView(panel, pp);

        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        if (drawer.getVisibility() != View.VISIBLE && !panel.isOpen()) fillDock(null);
        background.start();
        greeting.removeCallbacks(tick);
        tick.run();
        watchNetwork();
    }

    @Override protected void onPause() {
        background.stop();
        greeting.removeCallbacks(tick);
        if (networkCallback != null) {
            getSystemService(ConnectivityManager.class).unregisterNetworkCallback(networkCallback);
            networkCallback = null;
        }
        super.onPause();
    }

    /** Botón Inicio estando ya en el inicio: cierra la lista abierta. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        hideSaver();
        closePanel();
        closeDrawer();
    }

    @Override public void onBackPressed() {
        if (panel.isOpen()) closePanel();
        else closeDrawer();
    }

    /** Con el protector a la vista, cualquier botón vuelve al inicio. */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (saving) {
            if (event.getAction() == KeyEvent.ACTION_UP) hideSaver();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    // ---------- Panel y protector ----------

    private void openPanel() {
        dockArea.setVisibility(View.INVISIBLE);
        statusArea.setVisibility(View.INVISIBLE);
        panel.open();
    }

    private void closePanel() {
        if (!panel.isOpen()) return;
        panel.close();
        dockArea.setVisibility(View.VISIBLE);
        statusArea.setVisibility(View.VISIBLE);
        networkChip.requestFocus();
    }

    private void showSaver() {
        closePanel();
        saving = true;
        dockArea.setVisibility(View.INVISIBLE);
        statusArea.setVisibility(View.INVISIBLE);
        glow.setVisibility(View.INVISIBLE);
    }

    private void hideSaver() {
        if (!saving) return;
        saving = false;
        dockArea.setVisibility(View.VISIBLE);
        statusArea.setVisibility(View.VISIBLE);
        glow.setVisibility(View.VISIBLE);
    }

    // ---------- Encabezado ----------

    private void updateGreeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String s = h >= 5 && h < 12 ? "Buenos días" : h >= 12 && h < 19 ? "Buenas tardes" : "Buenas noches";
        greeting.setText(s + ", Familia");
    }

    private void updateWeather() {
        String city = prefs.getString("city", "");
        if (city.isEmpty()) {
            weatherChip.setText("Clima: elegir ciudad");
            return;
        }
        if (weatherChip.length() == 0) weatherChip.setText(city);
        Weather.fetch(city, report -> runOnUiThread(() -> weatherChip.setText(report)));
    }

    private void askCity() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(prefs.getString("city", ""));
        input.setHint("Nombre de tu ciudad");
        new AlertDialog.Builder(this)
                .setTitle("Ciudad del clima")
                .setView(input)
                .setPositiveButton("Guardar", (d, w) -> {
                    prefs.edit().putString("city", input.getText().toString().trim()).apply();
                    weatherChip.setText("");
                    updateWeather();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void watchNetwork() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        showNetwork(cm.getNetworkCapabilities(cm.getActiveNetwork()));
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) {
                runOnUiThread(() -> showNetwork(c));
            }
            @Override public void onLost(Network n) {
                runOnUiThread(() -> showNetwork(null));
            }
        };
        cm.registerDefaultNetworkCallback(networkCallback);
    }

    private void showNetwork(NetworkCapabilities c) {
        boolean online = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        String name = !online ? "Sin internet"
                : c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Cable" : "Wi-Fi";
        android.text.SpannableString s = new android.text.SpannableString("●  " + name + "   ☰");
        panel.setNetwork(online ? "Conectado" : "Sin internet");
        s.setSpan(new android.text.style.ForegroundColorSpan(online ? 0xFF4ADE80 : 0xFFF87171), 0, 1, 0);
        networkChip.setText(s);
    }

    private TextView chip(View.OnClickListener click) {
        TextView t = text("", 15);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnClickListener(click);
        t.setBackground(round(0x30FFFFFF, 18));
        t.setOnFocusChangeListener((v, focused) -> {
            t.setBackground(round(focused ? 0xFFFFFFFF : 0x30FFFFFF, 18));
            t.setTextColor(focused ? 0xFF111827 : Color.WHITE);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(10), 0, 0, 0);
        t.setLayoutParams(lp);
        return t;
    }

    // ---------- Barra ----------

    private List<String> dockApps() {
        List<String> out = new ArrayList<>();
        for (String p : prefs.getString("dock", DEFAULT_DOCK).split(",")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    private void saveDock(List<String> apps) {
        prefs.edit().putString("dock", String.join(",", apps)).apply();
    }

    private Intent launchIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private void fillDock(String focusPackage) {
        dock.removeAllViews();
        PackageManager pm = getPackageManager();
        View focus = null;
        for (String pkg : dockApps()) {
            Intent i = launchIntent(pkg);
            if (i == null) continue;
            try {
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                Drawable banner = pm.getActivityBanner(i);
                if (banner == null) banner = info.loadBanner(pm);
                String label = info.loadLabel(pm).toString();
                Card card = new Card(label, banner, info.loadIcon(pm), 90, 51);
                card.setOnClickListener(v -> open(i, label));
                card.setOnLongClickListener(v -> { dockMenu(pkg, label); return true; });
                add(dock, card, 90, 4);
                if (pkg.equals(focusPackage)) focus = card;
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        Card all = new Card("Todas las apps", null, null, 90, 51);
        all.setOnClickListener(this::openApps);
        add(dock, all, 90, 4);
        Card settings = new Card("Ajustes", null, null, 90, 51);
        settings.setOnClickListener(v -> open(new Intent(Settings.ACTION_SETTINGS), "Ajustes"));
        add(dock, settings, 90, 4);
        (focus != null ? focus : dock.getChildAt(0)).requestFocus();
    }

    private void dockMenu(String pkg, String label) {
        String[] options = {"Mover a la izquierda", "Mover a la derecha", "Quitar de la barra"};
        new AlertDialog.Builder(this).setTitle(label).setItems(options, (d, which) -> {
            List<String> apps = dockApps();
            int i = apps.indexOf(pkg);
            if (i < 0) return;
            apps.remove(i);
            if (which == 0) apps.add(Math.max(0, i - 1), pkg);
            if (which == 1) apps.add(Math.min(apps.size(), i + 1), pkg);
            saveDock(apps);
            fillDock(which == 2 ? null : pkg);
        }).show();
    }

    // ---------- Lista de todas las apps ----------

    private void openApps(View from) {
        lastFocused = from;
        grid.removeAllViews();
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> apps = new LinkedHashMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo r : pm.queryIntentActivities(query, 0)) {
                String pkg = r.activityInfo.packageName;
                if (!pkg.equals(getPackageName()) && !apps.containsKey(pkg)) apps.put(pkg, r);
            }
        }
        List<ResolveInfo> list = new ArrayList<>(apps.values());
        list.sort(Comparator.comparing(r -> r.loadLabel(pm).toString().toLowerCase(Locale.ROOT)));
        for (ResolveInfo r : list) {
            String pkg = r.activityInfo.packageName;
            String label = r.loadLabel(pm).toString();
            Intent launch = new Intent(Intent.ACTION_MAIN)
                    .setComponent(new ComponentName(pkg, r.activityInfo.name));
            Card card = new Card(label, r.activityInfo.loadBanner(pm), r.loadIcon(pm), 140, 79);
            card.setOnClickListener(v -> open(launch, label));
            card.setOnLongClickListener(v -> {
                List<String> current = dockApps();
                if (!current.contains(pkg)) {
                    current.add(pkg);
                    saveDock(current);
                    fillDock(null);
                    if (grid.getChildCount() > 0) v.requestFocus();
                }
                Toast.makeText(this, label + " está en la barra", Toast.LENGTH_SHORT).show();
                return true;
            });
            add(grid, card, 140, 10);
        }
        showDrawer();
    }

    private void showDrawer() {
        drawer.setVisibility(View.VISIBLE);
        drawer.setAlpha(0f);
        drawer.animate().alpha(1f).setDuration(250).start();
        drawer.scrollTo(0, 0);
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        drawer.setVisibility(View.GONE);
        grid.removeAllViews();
        fillDock(null);
        // vuelve al botón desde el que se abrió la lista
        if (lastFocused instanceof Card) {
            for (int i = 0; i < dock.getChildCount(); i++) {
                Card c = (Card) dock.getChildAt(i);
                if (c.label.equals(((Card) lastFocused).label)) c.requestFocus();
            }
        }
    }

    private void open(Intent intent, String label) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "No se pudo abrir " + label, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- Tarjetas ----------

    private void add(ViewGroup parent, Card card, int width, int margin) {
        ViewGroup.MarginLayoutParams lp = parent instanceof GridLayout
                ? new GridLayout.LayoutParams() : new LinearLayout.LayoutParams(-2, -2);
        lp.width = dp(width);
        lp.height = -2;
        lp.setMargins(dp(margin), dp(8), dp(margin), dp(8));
        parent.addView(card, lp);
    }

    private class Card extends LinearLayout {
        final String label;
        private final int color;

        Card(String label, Drawable banner, Drawable icon, int w, int h) {
            super(MainActivity.this);
            this.label = label;
            color = accent(banner != null ? banner : icon);
            setOrientation(VERTICAL);
            setFocusable(true);
            setClickable(true);
            setClipChildren(false);

            FrameLayout art = new FrameLayout(MainActivity.this);
            art.setBackground(round(0xFF2A3140, 12));
            art.setClipToOutline(true);
            ImageView image = new ImageView(MainActivity.this);
            if (banner != null) {
                image.setImageDrawable(banner);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.addView(image, new FrameLayout.LayoutParams(-1, -1));
            } else if (icon != null) {
                image.setImageDrawable(icon);
                art.addView(image, new FrameLayout.LayoutParams(dp(h - 20), dp(h - 20), Gravity.CENTER));
            } else {
                TextView t = text(label, w > 100 ? 15 : 12);
                t.setGravity(Gravity.CENTER);
                art.addView(t, new FrameLayout.LayoutParams(-1, -1));
            }
            View shine = new View(MainActivity.this);
            shine.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00FFFFFF, 0x88FFFFFF, 0x00FFFFFF}));
            shine.setRotation(18);
            shine.setScaleY(2f);
            shine.setVisibility(INVISIBLE);
            art.addView(shine, new FrameLayout.LayoutParams(dp(w / 3), -1));
            art.setElevation(dp(4));
            addView(art, new LayoutParams(dp(w), dp(h)));

            TextView name = text(label, 12);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setVisibility(INVISIBLE);
            LayoutParams np = new LayoutParams(dp(w), -2);
            np.topMargin = dp(8);
            addView(name, np);

            setOnFocusChangeListener((v, focused) -> {
                animate().scaleX(focused ? 1.16f : 1f).scaleY(focused ? 1.16f : 1f)
                        .translationY(focused ? -dp(6) : 0)
                        .setInterpolator(new OvershootInterpolator(2.5f)).setDuration(320).start();
                art.setElevation(dp(focused ? 18 : 4));
                art.setForeground(focused ? outline() : null);
                name.setVisibility(focused ? VISIBLE : INVISIBLE);
                shine.animate().cancel();
                shine.setVisibility(focused ? VISIBLE : INVISIBLE);
                if (focused) {
                    shine.setTranslationX(-dp(w / 2));
                    shine.animate().translationX(dp(w * 3 / 2)).setStartDelay(150).setDuration(900).start();
                    paintGlow(color);
                }
            });
        }
    }

    private void paintGlow(int color) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{(color & 0x00FFFFFF) | 0x66000000, color & 0x00FFFFFF});
        glow.setBackground(g);
        glow.setAlpha(0.2f);
        glow.animate().alpha(0.8f).setDuration(500).start();
    }

    /** Color dominante (el más vivo) del logo, para el resplandor. */
    private int accent(Drawable d) {
        int fallback = 0xFF5B7DB1;
        if (d == null) return fallback;
        Bitmap b = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888);
        Rect old = d.copyBounds();
        d.setBounds(0, 0, 32, 18);
        d.draw(new Canvas(b));
        d.setBounds(old);
        float r = 0, g = 0, bl = 0, total = 0;
        float[] hsv = new float[3];
        for (int x = 0; x < 32; x++) {
            for (int y = 0; y < 18; y++) {
                int c = b.getPixel(x, y);
                Color.colorToHSV(c, hsv);
                float weight = hsv[1] * hsv[1] * hsv[2] * Color.alpha(c) / 255f;
                if (weight < 0.15f) continue;
                r += Color.red(c) * weight;
                g += Color.green(c) * weight;
                bl += Color.blue(c) * weight;
                total += weight;
            }
        }
        b.recycle();
        return total == 0 ? fallback : Color.rgb((int) (r / total), (int) (g / total), (int) (bl / total));
    }

    // ---------- Utilidades ----------

    private TextClock clock(String f24, String f12, int size) {
        TextClock c = new TextClock(this);
        c.setFormat24Hour(f24);
        c.setFormat12Hour(f12);
        c.setTextSize(size);
        c.setTextColor(Color.WHITE);
        c.setShadowLayer(8, 0, 2, 0x80000000);
        return c;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private GradientDrawable outline() {
        GradientDrawable d = round(Color.TRANSPARENT, 12);
        d.setStroke(dp(3), Color.WHITE);
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
