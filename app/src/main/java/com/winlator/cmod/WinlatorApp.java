package com.winlator.cmod;

import android.app.Application;

import com.winlator.cmod.ui.UiStrings;
import com.winlator.cmod.ui.toast.ForegroundActivityTracker;

public class WinlatorApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        com.winlator.cmod.inputcontrols.ExternalController.initializeDevicePreferences(this);
        UiStrings.install(this);
        ForegroundActivityTracker.install(this);
    }
}
