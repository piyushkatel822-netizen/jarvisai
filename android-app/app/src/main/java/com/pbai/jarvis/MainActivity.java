package com.pbai.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.provider.Settings;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.util.Collections;

import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;

public class MainActivity extends Activity {
    private WebView webView;
    private AdView adView;
    private Button floatingButton;
    private PermissionRequest pendingPermission;
    private ValueCallback<Uri[]> fileCallback;
    private boolean enableAfterAudioPermission = false;

    private static final int AUDIO_REQUEST = 101;
    private static final int FILE_REQUEST = 102;
    private static final int OVERLAY_REQUEST = 103;

    private static final String HOME =
        "https://piyushkatel822-netizen.github.io/jarvisai/";

    private static final String TRUSTED_HOST =
        "piyushkatel822-netizen.github.io";

    private boolean isTrustedOrigin(Uri uri) {
        return uri != null
            && "https".equalsIgnoreCase(uri.getScheme())
            && TRUSTED_HOST.equalsIgnoreCase(uri.getHost());
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        setContentView(root);

        floatingButton = new Button(this);
        floatingButton.setOnClickListener(v -> toggleJarvis());
        root.addView(floatingButton, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        adView = new AdView(this);
        adView.setAdSize(AdSize.BANNER);
        adView.setAdUnitId(
            "ca-app-pub-3940256099942544/6300978111"
        );

        root.addView(adView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        MobileAds.initialize(this, status -> {
            runOnUiThread(() -> {
                adView.setAdListener(new AdListener() {
                    @Override
                    public void onAdLoaded() {
                        Toast.makeText(MainActivity.this, "AdMob: Banner Loaded!", Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onAdFailedToLoad(LoadAdError error) {
                        Toast.makeText(MainActivity.this, "AdMob Error: " + error.getCode() + " - " + error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
                adView.loadAd(new AdRequest.Builder().build());
            });
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        CookieManager.getInstance().setAcceptCookie(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                WebView view, WebResourceRequest request
            ) {
                Uri uri = request.getUrl();

                if (!request.isForMainFrame()) {
                    return false;
                }

                if (isTrustedOrigin(uri)) {
                    return false;
                }

                if (uri != null &&
                    ("https".equalsIgnoreCase(uri.getScheme()) ||
                     "http".equalsIgnoreCase(uri.getScheme()))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception e) {
                        Toast.makeText(
                            MainActivity.this,
                            "Cannot open external link",
                            Toast.LENGTH_SHORT
                        ).show();
                    }
                }
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    if (!isTrustedOrigin(request.getOrigin())) {
                        request.deny();
                        return;
                    }

                    String[] resources = request.getResources();
                    boolean audioOnly = resources.length > 0;

                    for (String resource : resources) {
                        if (!PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                .equals(resource)) {
                            audioOnly = false;
                        }
                    }

                    if (!audioOnly) {
                        request.deny();
                        return;
                    }

                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE
                        });
                    } else {
                        pendingPermission = request;
                        requestPermissions(
                            new String[]{Manifest.permission.RECORD_AUDIO},
                            AUDIO_REQUEST
                        );
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(
                WebView view,
                ValueCallback<Uri[]> callback,
                FileChooserParams params
            ) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }

                fileCallback = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");

                try {
                    startActivityForResult(
                        Intent.createChooser(intent, "Choose an image"),
                        FILE_REQUEST
                    );
                } catch (Exception e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(
                        MainActivity.this,
                        "Cannot open image picker",
                        Toast.LENGTH_SHORT
                    ).show();
                }
                return true;
            }
        });

        setupNativeBridge();
        webView.loadUrl(HOME);
        updateButton();
    }

    private void updateButton() {
        if (floatingButton == null) return;

        boolean running = getSharedPreferences(
            "jarvis", MODE_PRIVATE
        ).getBoolean("running", false);

        floatingButton.setText(
            running ? "Floating JARVIS: ON" : "Floating JARVIS: OFF"
        );
    }

    private void toggleJarvis() {
        boolean running = getSharedPreferences(
            "jarvis", MODE_PRIVATE
        ).getBoolean("running", false);

        if (running) {
            stopService(new Intent(this, FloatingJarvisService.class));
            getSharedPreferences("jarvis", MODE_PRIVATE)
                .edit().putBoolean("running", false).apply();
            updateButton();
            return;
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            enableAfterAudioPermission = true;
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO},
                AUDIO_REQUEST
            );
            return;
        }

        requestOverlayIfNeeded();
    }

    private void requestOverlayIfNeeded() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(intent, OVERLAY_REQUEST);
            return;
        }

        startJarvisService();
    }

    private void startJarvisService() {
        Intent intent = new Intent(this, FloatingJarvisService.class);

        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
            floatingButton.setText("Starting JARVIS...");
        } catch (Exception e) {
            Toast.makeText(
                this,
                "Cannot start JARVIS: " + e.getMessage(),
                Toast.LENGTH_LONG
            ).show();
            updateButton();
        }
    }

    private void setupNativeBridge() {
        if (!WebViewFeature.isFeatureSupported(
                WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Toast.makeText(
                this,
                "Secure JARVIS bridge is unavailable",
                Toast.LENGTH_LONG
            ).show();
            return;
        }

        WebViewCompat.addWebMessageListener(
            webView,
            "jarvisAndroid",
            Collections.singleton(
                "https://piyushkatel822-netizen.github.io"
            ),
            (view, message, sourceOrigin, isMainFrame, replyProxy) -> {
                if (!isMainFrame || !isTrustedOrigin(sourceOrigin)) return;

                String command = message.getData();
                if (command == null) return;

                command = command.trim();
                if (command.isEmpty() || command.length() > 500) return;

                boolean running = getSharedPreferences(
                    "jarvis", MODE_PRIVATE
                ).getBoolean("running", false);

                if (!running) {
                    replyProxy.postMessage("JARVIS is OFF");
                    return;
                }

                Intent intent = new Intent(
                    MainActivity.this,
                    FloatingJarvisService.class
                );
                intent.setAction("com.pbai.jarvis.COMMAND");
                intent.putExtra("command", command);

                try {
                    startService(intent);
                    replyProxy.postMessage("Command received");
                } catch (Exception e) {
                    replyProxy.postMessage("Could not send command");
                }
            }
        );
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode, String[] permissions, int[] results
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, results);

        if (requestCode == AUDIO_REQUEST && pendingPermission != null) {
            if (results.length > 0 &&
                results[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPermission.grant(new String[]{
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE
                });
            } else {
                pendingPermission.deny();
            }
            pendingPermission = null;
        }

        if (requestCode == AUDIO_REQUEST && enableAfterAudioPermission) {
            enableAfterAudioPermission = false;
            if (results.length > 0 &&
                    results[0] == PackageManager.PERMISSION_GRANTED) {
                requestOverlayIfNeeded();
            } else {
                Toast.makeText(this, "Microphone permission is required for voice JARVIS.", Toast.LENGTH_LONG).show();
                updateButton();
            }
        }
    }

    @Override
    protected void onActivityResult(
        int requestCode, int resultCode, Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OVERLAY_REQUEST) {
            if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                startJarvisService();
            } else {
                Toast.makeText(this, "Overlay permission was not granted.", Toast.LENGTH_LONG).show();
                updateButton();
            }
        }

        if (requestCode == FILE_REQUEST && fileCallback != null) {
            Uri result = (resultCode == RESULT_OK && data != null)
                ? data.getData() : null;

            fileCallback.onReceiveValue(
                result == null ? null : new Uri[]{result}
            );
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        if (adView != null) adView.pause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (adView != null) adView.resume();
        updateButton();
    }

    @Override
    protected void onDestroy() {
        if (pendingPermission != null) {
            pendingPermission.deny();
            pendingPermission = null;
        }

        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }

        if (webView != null) {
            webView.destroy();
            webView = null;
        }

        if (adView != null) {
            adView.destroy();
            adView = null;
        }

        super.onDestroy();
    }
}
