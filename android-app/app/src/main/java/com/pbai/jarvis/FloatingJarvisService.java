package com.pbai.jarvis;

import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

public class FloatingJarvisService extends Service {

    private WindowManager windowManager;
    private TextView bubble;
    private WindowManager.LayoutParams params;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        if (Build.VERSION.SDK_INT >= 23 &&
                !Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }

        showBubble();
    }

    private void showBubble() {
        if (bubble != null) return;

        try {
            windowManager = (WindowManager)
                    getSystemService(WINDOW_SERVICE);

            bubble = new TextView(this);
            bubble.setText("J");
            bubble.setTextColor(Color.WHITE);
            bubble.setTextSize(24);
            bubble.setGravity(Gravity.CENTER);
            bubble.setElevation(12f);

            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(Color.rgb(0, 110, 220));
            background.setStroke(3, Color.CYAN);
            bubble.setBackground(background);

            int overlayType = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            params = new WindowManager.LayoutParams(
                    64,
                    64,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT
            );

            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 30;
            params.y = 250;

            bubble.setOnTouchListener((view, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        view.setTag(new float[]{
                                event.getRawX(),
                                event.getRawY(),
                                params.x,
                                params.y
                        });
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float[] start = (float[]) view.getTag();

                        params.x = (int) (start[2]
                                + event.getRawX() - start[0]);
                        params.y = (int) (start[3]
                                + event.getRawY() - start[1]);

                        try {
                            windowManager.updateViewLayout(
                                    bubble, params
                            );
                        } catch (IllegalArgumentException ignored) {
                            return false;
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        float[] original = (float[]) view.getTag();

                        float dx = event.getRawX() - original[0];
                        float dy = event.getRawY() - original[1];

                        if (Math.abs(dx) < 10 &&
                                Math.abs(dy) < 10) {
                            Intent intent = new Intent(
                                    FloatingJarvisService.this,
                                    MainActivity.class
                            );
                            intent.addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK |
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            );
                            startActivity(intent);
                        }
                        return true;
                }
                return true;
            });

            windowManager.addView(bubble, params);

        } catch (SecurityException |
                 IllegalArgumentException |
                 IllegalStateException e) {
            bubble = null;
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null &&
                "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (bubble != null && windowManager != null) {
            try {
                windowManager.removeView(bubble);
            } catch (IllegalArgumentException ignored) {
            }
            bubble = null;
        }

        super.onDestroy();
    }
}
