package com.autoclick2x;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BotService extends AccessibilityService {

    static BotService instance;

    // Android limita las capturas a ~3 por segundo.
    private static final long SCAN_MS = 400, AFTER_CLICK_MS = 900;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private WindowManager wm;
    private Matcher matcher;
    private LinearLayout panel;
    private FrameLayout box;
    private WindowManager.LayoutParams boxParams;
    private TextView status;
    private Button toggle;
    private Rect area;
    private boolean running;
    private int generation, clicks;

    /** Detiene el bot al apagar la pantalla. */
    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            stop();
        }
    };
    private boolean receiverOn;

    @Override
    protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap b = BitmapFactory.decodeResource(getResources(), R.drawable.boton, o);
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        matcher = new Matcher(px, b.getWidth());
        registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        receiverOn = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        closeAll();
        if (receiverOn) unregisterReceiver(screenOff);
        receiverOn = false;
        instance = null;
        return super.onUnbind(intent);
    }

    /** Cierra el panel y desactiva el servicio de accesibilidad. */
    void shutDown() {
        closeAll();
        instance = null;
        disableSelf();
    }

    // ---------- Panel flotante ----------

    void showPanel() {
        if (panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 10);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(Ui.rounded(this, 0xF2172033, 16));

        status = Ui.text(this, "≡ Arrástrame", 14, Color.WHITE);
        status.setPadding(pad / 2, pad, pad / 2, pad);
        panel.addView(status);

        Ui.button(this, panel, "Área", Ui.NEUTRAL, v -> {
            stop();
            showBox();
        });
        toggle = Ui.button(this, panel, "▶ Activar", Ui.ACCENT, v -> {
            if (running) stop(); else start();
        });
        Ui.button(this, panel, "✕ Cerrar", Ui.DANGER, v -> closeAll());

        WindowManager.LayoutParams p = params(Ui.dp(this, 140),
                WindowManager.LayoutParams.WRAP_CONTENT, 0, Ui.dp(this, 80));
        status.setOnTouchListener(dragger(panel, p, false));
        wm.addView(panel, p);
    }

    private void showBox() {
        if (box != null) return;
        box = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x4000FF00);
        bg.setStroke(6, Color.GREEN);
        box.setBackground(bg);

        TextView label = new TextView(this);
        label.setText("Selecciona un rango\n(mueve aquí, estira con ◢)");
        label.setTextColor(Color.WHITE);
        label.setShadowLayer(6, 0, 0, Color.BLACK);
        label.setGravity(Gravity.CENTER);
        box.addView(label, new FrameLayout.LayoutParams(-1, -1));

        TextView handle = new TextView(this);
        handle.setText("◢");
        handle.setTextSize(30);
        handle.setTextColor(Color.GREEN);
        handle.setPadding(30, 30, 8, 0);
        box.addView(handle, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END));

        boxParams = params(500, 400, 200, 600);
        label.setOnTouchListener(dragger(box, boxParams, false));
        handle.setOnTouchListener(dragger(box, boxParams, true));
        wm.addView(box, boxParams);
    }

    private WindowManager.LayoutParams params(int w, int h, int x, int y) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = x;
        p.y = y;
        return p;
    }

    private View.OnTouchListener dragger(View window, WindowManager.LayoutParams p, boolean resize) {
        return new View.OnTouchListener() {
            float downX, downY;
            int startA, startB;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startA = resize ? p.width : p.x;
                    startB = resize ? p.height : p.y;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int a = startA + (int) (e.getRawX() - downX);
                    int b = startB + (int) (e.getRawY() - downY);
                    if (resize) {
                        p.width = Math.max(150, a);
                        p.height = Math.max(150, b);
                    } else {
                        p.x = a;
                        p.y = b;
                    }
                    wm.updateViewLayout(window, p);
                }
                return true;
            }
        };
    }

    // ---------- Bot ----------

    private void start() {
        if (box != null) {
            int[] at = new int[2];
            box.getLocationOnScreen(at);
            area = new Rect(at[0], at[1], at[0] + box.getWidth(), at[1] + box.getHeight());
            wm.removeView(box);
            box = null;
        }
        if (area == null) {
            showBox();
            status.setText("Ajusta el área y pulsa ▶");
            return;
        }
        running = true;
        clicks = 0;
        generation++;
        toggle.setText("■ Parar");
        status.setText("Buscando 2X…");
        next(generation, SCAN_MS);
    }

    private void stop() {
        running = false;
        generation++;
        if (toggle != null) toggle.setText("▶ Activar");
        if (status != null) status.setText("≡ Detenido");
    }

    private void next(int gen, long delay) {
        main.postDelayed(() -> scan(gen), delay);
    }

    private void scan(int gen) {
        if (!running || gen != generation) return;
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult result) {
                HardwareBuffer buffer = result.getHardwareBuffer();
                Bitmap hard = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                Bitmap full = hard == null ? null : hard.copy(Bitmap.Config.ARGB_8888, false);
                buffer.close();
                if (full == null) {
                    main.post(() -> next(gen, SCAN_MS));
                    return;
                }
                Rect r = new Rect(area);
                Matcher.Hit hit = null;
                if (r.intersect(0, 0, full.getWidth(), full.getHeight())) {
                    int[] px = new int[r.width() * r.height()];
                    full.getPixels(px, 0, r.width(), r.left, r.top, r.width(), r.height());
                    hit = matcher.find(px, r.width(), r.height());
                }
                full.recycle();
                Matcher.Hit found = hit;
                main.post(() -> {
                    if (!running || gen != generation) return;
                    if (found != null) {
                        tap(r.left + found.x + found.size / 2, r.top + found.y + found.size / 2);
                        status.setText("Clics: " + (++clicks));
                        next(gen, AFTER_CLICK_MS);
                    } else {
                        next(gen, SCAN_MS);
                    }
                });
            }

            @Override
            public void onFailure(int errorCode) {
                main.post(() -> {
                    if (!running || gen != generation) return;
                    status.setText("Sin captura (código " + errorCode + ")");
                    next(gen, AFTER_CLICK_MS);
                });
            }
        });
    }

    private void tap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60))
                .build();
        dispatchGesture(gesture, null, null);
    }

    private void closeAll() {
        stop();
        if (box != null) wm.removeView(box);
        if (panel != null) wm.removeView(panel);
        box = null;
        panel = null;
        toggle = null;
        status = null;
        area = null;
    }
}
