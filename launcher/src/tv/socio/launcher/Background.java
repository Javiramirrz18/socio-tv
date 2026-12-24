package tv.socio.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.File;
import java.util.*;

/** Fondo rotativo: fotos de la carpeta "fondos" o, si no hay, paisajes dibujados. */
public class Background extends View {
    private static final long INTERVAL = 45000, FADE = 1500;
    private static final int[][] SCENES = {
        // cielo arriba, cielo abajo, astro, monte lejano, monte medio, frente
        {0xFF0B1D3A, 0xFF4A6FA5, 0xFFF4D19B, 0xFF2F4B6E, 0xFF17293F, 0xFF0A131F},
        {0xFF2D1B4E, 0xFFF28C6F, 0xFFFFD59A, 0xFF7A4A72, 0xFF44294F, 0xFF1C1128},
        {0xFF02111B, 0xFF12505B, 0xFFE8F6F3, 0xFF11434A, 0xFF0A2C33, 0xFF04171C},
        {0xFF3A6EA5, 0xFFBFE0F5, 0xFFFFF4C2, 0xFF6E9F8D, 0xFF3F6F58, 0xFF1F3D2F},
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap current, previous;
    private long changedAt;
    private int index = 0;

    private final Runnable next = new Runnable() {
        @Override public void run() {
            index++;
            load();
            postDelayed(this, INTERVAL);
        }
    };

    public Background(Context c) { super(c); }

    public void start() { stop(); postDelayed(next, INTERVAL); }
    public void stop() { removeCallbacks(next); animate().cancel(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { load(); }

    /** Acercamiento lento. Se corrige la escala de animaciones del sistema para que dure lo previsto. */
    private void zoom() {
        float speed = android.provider.Settings.Global.getFloat(getContext().getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (speed <= 0) return;
        boolean in = index % 2 == 0;
        animate().cancel();
        setScaleX(in ? 1f : 1.07f);
        setScaleY(in ? 1f : 1.07f);
        animate().scaleX(in ? 1.07f : 1f).scaleY(in ? 1.07f : 1f)
                .setInterpolator(new android.view.animation.LinearInterpolator())
                .setDuration((long) (INTERVAL / speed)).start();
    }

    private List<File> photos() {
        List<File> out = new ArrayList<>();
        File dir = getContext().getExternalFilesDir("fondos");
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            for (File f : files) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")) out.add(f);
            }
        }
        Collections.sort(out);
        return out;
    }

    private void load() {
        if (getWidth() == 0) return;
        List<File> files = photos();
        Bitmap b = files.isEmpty() ? null : decode(files.get(index % files.size()));
        if (b == null) b = draw(SCENES[index % SCENES.length], index);
        previous = current;
        current = b;
        changedAt = System.currentTimeMillis();
        zoom();
        invalidate();
    }

    private Bitmap decode(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= getWidth()
                && o.outHeight / (o.inSampleSize * 2) >= getHeight()) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private Bitmap draw(int[] s, int seed) {
        int w = 960, h = 540;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h * 0.8f, s[0], s[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        float sx = w * 0.72f, sy = h * 0.27f;
        p.setShader(new RadialGradient(sx, sy, 150, (s[2] & 0x00FFFFFF) | 0x66000000,
                s[2] & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(sx, sy, 150, p);
        p.setShader(null);
        p.setColor(s[2]);
        c.drawCircle(sx, sy, 38, p);
        Random r = new Random(seed * 31L + 7);
        for (int layer = 0; layer < 3; layer++) {
            float base = h * (0.62f + layer * 0.12f);
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, base);
            float x = 0, y = base;
            while (x < w) {
                float nx = x + 120 + r.nextInt(120);
                float ny = base - r.nextInt(130 - layer * 35);
                path.quadTo((x + nx) / 2, Math.min(y, ny) - 25, nx, ny);
                x = nx;
                y = ny;
            }
            path.lineTo(x, h);
            path.close();
            p.setColor(s[3 + layer]);
            c.drawPath(path, p);
        }
        return b;
    }

    @Override protected void onDraw(Canvas c) {
        if (current == null) return;
        float t = Math.min(1f, (System.currentTimeMillis() - changedAt) / (float) FADE);
        if (previous != null && t < 1f) cover(c, previous, 255);
        cover(c, current, previous == null ? 255 : (int) (255 * t));
        // sombra abajo y arriba para que se lean el reloj y las tarjetas
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(0, getHeight() * 0.5f, 0, getHeight(),
                0x00000000, 0xB0000000, Shader.TileMode.CLAMP));
        c.drawRect(0, getHeight() * 0.5f, getWidth(), getHeight(), paint);
        paint.setShader(new LinearGradient(0, 0, 0, getHeight() * 0.3f,
                0x80000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, getWidth(), getHeight() * 0.3f, paint);
        paint.setShader(null);
        if (t < 1f) postInvalidateOnAnimation();
        else previous = null;
    }

    private void cover(Canvas c, Bitmap b, int alpha) {
        float scale = Math.max(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        float x = (getWidth() - w) / 2, y = (getHeight() - h) / 2;
        paint.setAlpha(alpha);
        c.drawBitmap(b, null, new RectF(x, y, x + w, y + h), paint);
    }
}
