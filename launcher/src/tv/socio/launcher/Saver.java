package tv.socio.launcher;

import android.service.dreams.DreamService;
import android.view.Gravity;
import android.widget.*;

/** Protector de pantalla: los mismos fondos con el reloj, que cambia de sitio para no marcar el panel. */
public class Saver extends DreamService {
    private Background background;
    private LinearLayout box;
    private int corner;

    private final Runnable move = new Runnable() {
        @Override public void run() {
            int[] gravity = {Gravity.BOTTOM | Gravity.START, Gravity.TOP | Gravity.END,
                    Gravity.BOTTOM | Gravity.END, Gravity.TOP | Gravity.START};
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
            lp.gravity = gravity[corner++ % gravity.length];
            box.setLayoutParams(lp);
            box.postDelayed(this, 60000);
        }
    };

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        FrameLayout root = new FrameLayout(this);
        background = new Background(this);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(clock("H:mm", "h:mm", 72));
        box.addView(clock("EEEE, d 'de' MMMM", "EEEE, d 'de' MMMM", 20));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        int m = Math.round(48 * getResources().getDisplayMetrics().density);
        lp.setMargins(m, m, m, m);
        root.addView(box, lp);
        setContentView(root);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        background.start();
        move.run();
    }

    @Override public void onDreamingStopped() {
        background.stop();
        box.removeCallbacks(move);
        super.onDreamingStopped();
    }

    private TextClock clock(String f24, String f12, int size) {
        TextClock c = new TextClock(this);
        c.setFormat24Hour(f24);
        c.setFormat12Hour(f12);
        c.setTextSize(size);
        c.setTextColor(0xFFFFFFFF);
        c.setShadowLayer(8, 0, 2, 0x80000000);
        return c;
    }
}
