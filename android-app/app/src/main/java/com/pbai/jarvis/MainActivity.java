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
        root.addView(floatingButton);
        floatingButton.setOnClickListener(v -> toggleJarvis());

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ));

        adView = new AdView(this);
        adView.setAdSize(AdSize.BANNER);
        adView.setAdUnitId(
            "ca-app-pub-3940256099942544/6300978111"
        );

        root.addView(adView);

        MobileAds.initialize(this, status ->
            runOnUiThread(() ->
                adView.loadAd(new AdRequest.Builder().build())
            )
        );

        setupWebView();
        setupNativeBridge();
        webView.loadUrl(HOME);
        updateButton();
    }

    private void updateButton() {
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
            Intent stop = new Intent(this, FloatingJarvisService.class);
            stopService(stop);

            getSharedPreferences("jarvis", MODE_PRIVATE)
                    .edit()
                    .putBoolean("running", false)
                    .apply();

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
        if (Build.VERSION.SDK_INT >= 23 &&
                !Settings.canDrawOverlays(this)) {

            Intent permissionIntent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );

            startActivityForResult(permissionIntent, OVERLAY_REQUEST);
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
        }
    }


    private void setupNativeBridge() {
        if (!WebViewFeature.isFeatureSupported(
                WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Toast.makeText(this,
                    "Secure JARVIS bridge is unavailable",
                    Toast.LENGTH_LONG).show();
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

    private void setupWebView() {
        WebSettings settings = webView.getSettings();

        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setMixedContentMode(
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        );

        CookieManager.getInstance().setAcceptCookie(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                WebView view,
                WebResourceRequest request
            ) {
                Uri uri = request.getUrl();

                if (!request.isForMainFrame()) return false;
                if (isTrustedOrigin(uri)) return false;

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
                        enableAfterAudioPermission = false;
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
                FileChooserParams fileParams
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
                }

                return true;
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] results
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, results);

        if (requestCode == AUDIO_REQUEST) {
            boolean granted = results.length > 0 &&
                results[0] == PackageManager.PERMISSION_GRANTED;

            if (pendingPermission != null) {
                if (granted) {
                    pendingPermission.grant(new String[]{
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    });
                } else {
                    pendingPermission.deny();
                }

                pendingPermission = null;
            }

            if (enableAfterAudioPermission && granted) {
                enableAfterAudioPermission = false;
                requestOverlayIfNeeded();
            } else {
                enableAfterAudioPermission = false;
            }
        }
    }

    @Override
    protected void onActivityResult(
        int requestCode,
        int resultCode,
        Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OVERLAY_REQUEST) {
            if (Build.VERSION.SDK_INT < 23 ||
                    Settings.canDrawOverlays(this)) {
                startJarvisService();
            } else {
                Toast.makeText(
                    this,
                    "Floating permission not granted",
                    Toast.LENGTH_SHORT
                ).show();
            }
            return;
        }

        if (requestCode == FILE_REQUEST && fileCallback != null) {
            Uri result = resultCode == RESULT_OK && data != null
                ? data.getData() : null;

            fileCallback.onReceiveValue(
                result == null ? null : new Uri[]{result}
            );

            fileCallback = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (adView != null) adView.resume();
        updateButton();
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        if (adView != null) adView.pause();
        super.onPause();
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
