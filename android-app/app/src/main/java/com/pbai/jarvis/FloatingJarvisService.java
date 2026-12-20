package com.pbai.jarvis;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;
import android.content.pm.ServiceInfo;

public class FloatingJarvisService extends Service {

    private static final String CHANNEL_ID = "jarvis_assistant";
    private static final int NOTIFICATION_ID = 1001;

    private WindowManager windowManager;
    private TextView bubble;
    private WindowManager.LayoutParams params;
    private VoiceAssistant voiceAssistant;

    private void setRunning(boolean value) {
        getSharedPreferences("jarvis", MODE_PRIVATE)
                .edit()
                .putBoolean("running", value)
                .apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();

        createNotificationChannel();

        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                        NOTIFICATION_ID,
                        buildNotification("Starting JARVIS"),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                );
            } else {
                startForeground(
                        NOTIFICATION_ID,
                        buildNotification("Starting JARVIS")
                );
            }

            if (Build.VERSION.SDK_INT >= 23
                    && !Settings.canDrawOverlays(this)) {
                stopSelf();
                return;
            }

            showBubble();

            if (bubble == null) {
                stopSelf();
                return;
            }

            setRunning(true);

            voiceAssistant = new VoiceAssistant(
                    this,
                    new VoiceAssistant.VoiceCallback() {

                @Override
                public void onStatus(String status) {
                    updateNotification(status);
                }

                @Override
                public void onWakeWord() {
                    updateNotification("JARVIS activated");
                }

                @Override
                public void onAssistantOff() {
                    updateNotification("JARVIS standby");
                }

                @Override
                public void onText(String text) {
                    executeCommand(text);
                }
            });

            voiceAssistant.start();

        } catch (Exception e) {
            setRunning(false);
            stopSelf();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "JARVIS Assistant",
                    NotificationManager.IMPORTANCE_LOW
            );

            channel.setDescription(
                    "Visible notification while JARVIS is active");

            getSystemService(NotificationManager.class)
                    .createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String status) {
        Intent openIntent = new Intent(this, MainActivity.class);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder =
                Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(this, CHANNEL_ID)
                        : new Notification.Builder(this);

        return builder
                .setContentTitle("JARVIS AI")
                .setContentText(status)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String status) {
        NotificationManager manager =
                (NotificationManager) getSystemService(
                        Context.NOTIFICATION_SERVICE);

        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(status));
        }
    }

    private void showBubble() {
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

            int type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            params = new WindowManager.LayoutParams(
                    64,
                    64,
                    type,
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

                        params.x = (int) (
                                start[2] + event.getRawX() - start[0]);

                        params.y = (int) (
                                start[3] + event.getRawY() - start[1]);

                        try {
                            windowManager.updateViewLayout(bubble, params);
                        } catch (Exception ignored) {}

                        return true;

                    case MotionEvent.ACTION_UP:
                        float[] original = (float[]) view.getTag();

                        float dx = event.getRawX() - original[0];
                        float dy = event.getRawY() - original[1];

                        if (Math.abs(dx) < 10 && Math.abs(dy) < 10) {
                            Intent intent = new Intent(
                                    FloatingJarvisService.this,
                                    MainActivity.class
                            );

                            intent.addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            );

                            startActivity(intent);
                        }
                        return true;
                }

                return true;
            });

            windowManager.addView(bubble, params);

        } catch (Exception e) {
            bubble = null;
        }
    }

    private void openApp(String packageName, String appName) {
        try {
            Intent launch = getPackageManager()
                    .getLaunchIntentForPackage(packageName);

            if (launch == null) {
                voiceAssistant.speak(appName + " is not installed");
                return;
            }

            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
            voiceAssistant.speak("Opening " + appName);

        } catch (Exception e) {
            voiceAssistant.speak("Cannot open " + appName);
        }
    }

    private void executeCommand(String text) {
        if (voiceAssistant == null || text == null) return;

        String command = text.toLowerCase().trim();

        // Remove optional wake-word prefix from typed commands.
        if (command.startsWith("jarvis ")) {
            command = command.substring(7).trim();
        }

        try {
            // WhatsApp draft for a specific phone number.
            if (command.startsWith("whatsapp to ")
                    && command.contains(" message ")) {

                String data = command.substring("whatsapp to ".length());
                int split = data.indexOf(" message ");

                String number = data.substring(0, split).replaceAll("[^0-9+]", "");
                String body = data.substring(split + 9).trim();

                if (!number.matches("\\+?[0-9]{10,15}") || body.isEmpty()) {
                    voiceAssistant.speak("Please provide a valid phone number and message.");
                    return;
                }

                String cleanNumber = number.replace("+", "");
                String url = "https://wa.me/" + cleanNumber
                        + "?text=" + android.net.Uri.encode(body);

                Intent whatsappDraft = new Intent(
                        Intent.ACTION_VIEW,
                        android.net.Uri.parse(url)
                );
                whatsappDraft.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(whatsappDraft);

                voiceAssistant.speak("WhatsApp chat draft opened. Please review and send manually.");

            // SMS draft for a specific phone number.
            } else if (command.startsWith("sms to ")
                    && command.contains(" message ")) {

                String data = command.substring("sms to ".length());
                int split = data.indexOf(" message ");

                String number = data.substring(0, split).replaceAll("[^0-9+]", "");
                String body = data.substring(split + 9).trim();

                if (!number.matches("\\+?[0-9]{10,15}") || body.isEmpty()) {
                    voiceAssistant.speak("Please provide a valid phone number and message.");
                    return;
                }

                Intent smsDraft = new Intent(
                        Intent.ACTION_SENDTO,
                        android.net.Uri.parse("smsto:" + number)
                );
                smsDraft.putExtra("sms_body", body);
                smsDraft.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(smsDraft);

                voiceAssistant.speak("SMS draft opened. Please review and send manually.");

            } else if (command.startsWith("write whatsapp message ")
                    || command.startsWith("draft whatsapp message ")
                    || command.startsWith("compose whatsapp message ")) {

                String messageBody = command
                        .replaceFirst("^(write|draft|compose) whatsapp message\\s+", "")
                        .trim();

                if (messageBody.isEmpty()) {
                    voiceAssistant.speak("Please tell me the WhatsApp message.");
                    return;
                }

                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, messageBody);
                share.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                startActivity(Intent.createChooser(share, "Send message with"));
                voiceAssistant.speak("WhatsApp message is ready. Choose WhatsApp and review before sending.");

            // Create an SMS draft. User chooses recipient and confirms sending.
            } else if (command.startsWith("write message ")
                    || command.startsWith("draft message ")
                    || command.startsWith("compose message ")) {

                String messageBody;

                if (command.startsWith("write message ")) {
                    messageBody = command.substring("write message ".length()).trim();
                } else if (command.startsWith("draft message ")) {
                    messageBody = command.substring("draft message ".length()).trim();
                } else {
                    messageBody = command.substring("compose message ".length()).trim();
                }

                if (messageBody.isEmpty()) {
                    voiceAssistant.speak("Please tell me the message.");
                    return;
                }

                Intent sms = new Intent(
                        Intent.ACTION_SENDTO,
                        android.net.Uri.parse("smsto:")
                );
                sms.putExtra("sms_body", messageBody);
                sms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                startActivity(sms);
                voiceAssistant.speak("Message draft is ready. Please choose the recipient and review before sending.");

            } else if (command.contains("open whatsapp")
                    || command.contains("whatsapp kholo")) {

                Intent whatsapp = getPackageManager()
                        .getLaunchIntentForPackage("com.whatsapp");

                if (whatsapp == null) {
                    whatsapp = getPackageManager()
                            .getLaunchIntentForPackage("com.whatsapp.w4b");
                }

                if (whatsapp != null) {
                    whatsapp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(whatsapp);
                    voiceAssistant.speak("Opening WhatsApp");
                } else {
                    voiceAssistant.speak("WhatsApp is not installed");
                }

            } else if (command.contains("open telegram")
                    || command.contains("telegram kholo")) {

                openApp("org.telegram.messenger", "Telegram");

            } else if (command.contains("open instagram")
                    || command.contains("instagram kholo")) {

                openApp("com.instagram.android", "Instagram");

            } else if (command.contains("open chrome")
                    || command.contains("chrome kholo")) {

                openApp("com.android.chrome", "Chrome");

            } else if (command.contains("open gmail")
                    || command.contains("gmail kholo")) {

                openApp("com.google.android.gm", "Gmail");

            } else if (command.contains("open photos")
                    || command.contains("open google photos")
                    || command.contains("photos kholo")) {

                openApp("com.google.android.apps.photos", "Google Photos");

            } else if (command.contains("open play store")
                    || command.contains("play store kholo")) {

                openApp("com.android.vending", "Play Store");

            } else if (command.contains("open youtube music")
                    || command.contains("youtube music kholo")) {

                openApp("com.google.android.apps.youtube.music", "YouTube Music");

            } else if (command.contains("open phone")
                    || command.contains("phone kholo")
                    || command.contains("dialer kholo")) {

                Intent phone = new Intent(Intent.ACTION_DIAL);
                phone.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(phone);
                voiceAssistant.speak("Opening phone");

            } else if (command.contains("open messages")
                    || command.contains("messages kholo")) {

                Intent messages = new Intent(Intent.ACTION_MAIN);
                messages.addCategory(Intent.CATEGORY_APP_MESSAGING);
                messages.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(messages);
                voiceAssistant.speak("Opening messages");

            } else if (command.contains("open clock")
                    || command.contains("clock kholo")) {

                Intent clock = new Intent(Intent.ACTION_MAIN);
                clock.setAction("android.intent.action.SHOW_ALARMS");
                clock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(clock);
                voiceAssistant.speak("Opening clock");

            } else if (command.contains("open gallery")
                    || command.contains("gallery kholo")) {

                Intent gallery = new Intent(Intent.ACTION_GET_CONTENT);
                gallery.setType("image/*");
                gallery.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(Intent.createChooser(gallery, "Open Gallery"));
                voiceAssistant.speak("Opening gallery");

            } else if (command.contains("open camera")
                    || command.contains("camera kholo")) {

                Intent camera = new Intent(
                        android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
                camera.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(camera);
                voiceAssistant.speak("Opening camera");

            } else if (command.contains("open settings")
                    || command.contains("settings kholo")) {

                Intent settings = new Intent(
                        android.provider.Settings.ACTION_SETTINGS);
                settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(settings);
                voiceAssistant.speak("Opening settings");

            } else if (command.contains("open browser")
                    || command.contains("browser kholo")) {

                Intent browser = new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://www.google.com"));
                browser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(browser);
                voiceAssistant.speak("Opening browser");

            } else if (command.contains("open youtube")
                    || command.contains("youtube kholo")) {

                Intent youtube = new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://www.youtube.com"));
                youtube.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(youtube);
                voiceAssistant.speak("Opening YouTube");

            } else if (command.contains("open maps")
                    || command.contains("maps kholo")) {

                Intent maps = new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://maps.google.com"));
                maps.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(maps);
                voiceAssistant.speak("Opening maps");

            } else if (command.contains("volume up")
                    || command.contains("increase volume")
                    || command.contains("volume badhao")) {

                AudioManager audio = (AudioManager)
                        getSystemService(AUDIO_SERVICE);
                audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE,
                        AudioManager.FLAG_SHOW_UI);
                voiceAssistant.speak("Volume increased");

            } else if (command.contains("volume down")
                    || command.contains("decrease volume")
                    || command.contains("volume kam karo")) {

                AudioManager audio = (AudioManager)
                        getSystemService(AUDIO_SERVICE);
                audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI);
                voiceAssistant.speak("Volume decreased");

            } else if (command.contains("unmute")) {

                AudioManager audio = (AudioManager)
                        getSystemService(AUDIO_SERVICE);
                audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE,
                        AudioManager.FLAG_SHOW_UI);
                voiceAssistant.speak("Media unmuted");

            } else if (command.contains("mute")) {

                AudioManager audio = (AudioManager)
                        getSystemService(AUDIO_SERVICE);
                audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_MUTE,
                        AudioManager.FLAG_SHOW_UI);
                voiceAssistant.speak("Media muted");

            } else if (command.contains("go home")
                    || command.contains("home screen")
                    || command.contains("ghar jao")) {

                Intent home = new Intent(Intent.ACTION_MAIN);
                home.addCategory(Intent.CATEGORY_HOME);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(home);

            } else if (command.equals("go back")
                    || command.equals("back jao")) {

                boolean done = JarvisAccessibilityService.performJarvisAction(
                        android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);

                voiceAssistant.speak(done
                        ? "Going back"
                        : "Please enable JARVIS Navigation Support in Android Accessibility Settings");

            } else if (command.equals("power menu")
                    || command.equals("open power menu")
                    || command.equals("shutdown phone")
                    || command.equals("turn off phone")) {

                boolean done = JarvisAccessibilityService.performJarvisAction(
                        android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG);

                voiceAssistant.speak(done
                        ? "Power menu opened. Please confirm on your phone."
                        : "Please enable JARVIS Navigation Support in Android Accessibility Settings");

            } else if (command.contains("what time")
                    || command.equals("time")) {

                String time = new java.text.SimpleDateFormat(
                        "hh:mm a", java.util.Locale.getDefault())
                        .format(new java.util.Date());
                voiceAssistant.speak("The time is " + time);

            } else if (command.contains("what date")
                    || command.contains("today date")) {

                String date = new java.text.SimpleDateFormat(
                        "dd MMMM yyyy", java.util.Locale.getDefault())
                        .format(new java.util.Date());
                voiceAssistant.speak("Today's date is " + date);

            } else if (command.contains("who are you")
                    || command.contains("introduce yourself")) {

                voiceAssistant.speak(
                        "I am JARVIS, your Android voice assistant");

            } else {

                voiceAssistant.speak(
                        "I heard " + text
                        + ". This command is not supported yet");
            }

        } catch (Exception e) {
            voiceAssistant.speak("Sorry, I could not complete that action");
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null
                && "com.pbai.jarvis.COMMAND".equals(intent.getAction())) {
            String command = intent.getStringExtra("command");

            if (voiceAssistant != null
                    && command != null
                    && !command.trim().isEmpty()
                    && command.length() <= 500) {
                executeCommand(command.trim());
            }
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (voiceAssistant != null) {
            voiceAssistant.stop();
            voiceAssistant = null;
        }

        if (bubble != null && windowManager != null) {
            try {
                windowManager.removeView(bubble);
            } catch (Exception ignored) {}

            bubble = null;
        }

        setRunning(false);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
