package com.pbai.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class JarvisAccessibilityService extends AccessibilityService {

    private static volatile JarvisAccessibilityService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    public static boolean performJarvisAction(int action) {
        JarvisAccessibilityService service = instance;
        return service != null && service.performGlobalAction(action);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // No screen content is collected or stored.
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }
}
