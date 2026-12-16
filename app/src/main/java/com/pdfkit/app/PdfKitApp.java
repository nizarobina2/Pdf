package com.pdfkit.app;

import android.app.Application;

import com.pdfkit.app.util.Prefs;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PdfKitApp extends Application {

    private static ExecutorService io;
    private static ExecutorService render;
    private static PdfKitApp instance;

    public static ExecutorService io() {
        return io;
    }

    public static ExecutorService render() {
        return render;
    }

    public static PdfKitApp get() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        io = Executors.newFixedThreadPool(Math.max(2, Runtime.getRuntime().availableProcessors() - 1));
        render = Executors.newFixedThreadPool(2);
        try {
            com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(getApplicationContext());
        } catch (Throwable ignored) {
        }
        Prefs.applyTheme(this);
    }
}
