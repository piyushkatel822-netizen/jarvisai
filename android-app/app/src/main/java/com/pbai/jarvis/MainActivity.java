package com.pbai.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.provider.Settings;
import android.os.Build;
import android.widget.Button;

import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;

public class MainActivity extends Activity {
    private WebView webView;
    private AdView adView;
    private PermissionRequest pendingPermission;
    private ValueCallback<Uri[]> fileCallback;

    private static final int AUDIO_REQUEST = 101;
    private static final int FILE_REQUEST = 102;
private static final int OVERLAY_REQUEST = 103;
private Button floatingButton;
private boolean bubbleRunning = false;
    private VoiceAssistant voiceAssistant;
    private Button talkButton;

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

        voiceAssistant = new VoiceAssistant(
            this,
            new VoiceAssistant.VoiceCallback() {
                @Override
                public void onStatus(String status) {
                    runOnUiThread(() ->
                        Toast.makeText(
                            MainActivity.this,
                            status,
                            Toast.LENGTH_SHORT
                        ).show()
                    );
                }

                @Override
                public void onText(String text) {
                    runOnUiThread(() -> {
                        Toast.makeText(
                            MainActivity.this,
                            "You: " + text,
                            Toast.LENGTH_LONG
                        ).show();

                        voiceAssistant.speak(
                            "I heard you say: " + text
                        );
                    });
                }
            }
        );

        talkButton = new Button(this);
        talkButton.setText("Talk to JARVIS");
        root.addView(talkButton);

        talkButton.setOnClickListener(v -> {
            if (checkSelfPermission(
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED) {
                voiceAssistant.startListening();
            } else {
                requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    AUDIO_REQUEST
                );
            }
        });

        floatingButton = new Button(this);
        floatingButton.setText("Enable Floating JARVIS");
        root.addView(floatingButton);

        floatingButton.setOnClickListener(v -> {
            if (bubbleRunning) {
                stopService(new Intent(
                    MainActivity.this,
                    FloatingJarvisService.class
                ));
                bubbleRunning = false;
                floatingButton.setText("Enable Floating JARVIS");
                return;
            }

            if (Build.VERSION.SDK_INT >= 23 &&
                    !Settings.canDrawOverlays(MainActivity.this)) {
                Intent permissionIntent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
                );
                startActivityForResult(
                    permissionIntent, OVERLAY_REQUEST
                );
            } else {
                startFloatingJarvis();
            }
        });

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

        webView.loadUrl(HOME);
    }


    private void startFloatingJarvis() {
        if (Build.VERSION.SDK_INT >= 23 &&
                !Settings.canDrawOverlays(this)) {
            return;
        }

        Intent serviceIntent =
            new Intent(this, FloatingJarvisService.class);

        startService(serviceIntent);
        bubbleRunning = true;
        floatingButton.setText("Stop Floating JARVIS");
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode, String[] permissions, int[] results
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

            if (granted && voiceAssistant != null) {
                voiceAssistant.startListening();
            }
        }
    }

    @Override
    protected void onActivityResult(
        int requestCode, int resultCode, Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OVERLAY_REQUEST) {
            if (Build.VERSION.SDK_INT < 23 ||
                    Settings.canDrawOverlays(this)) {
                startFloatingJarvis();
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

        if (voiceAssistant != null) {
            voiceAssistant.destroy();
        }

        super.onDestroy();
    }
}
