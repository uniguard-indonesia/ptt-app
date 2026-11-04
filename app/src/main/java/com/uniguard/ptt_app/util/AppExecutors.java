package com.uniguard.ptt_app.util;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared executors, replacing the per-class single-thread executors and ad hoc threads.
 */
public final class AppExecutors {
    private static final AppExecutors INSTANCE = new AppExecutors();

    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Executor main = mainHandler::post;

    private AppExecutors() {
    }

    @NonNull
    public static AppExecutors get() {
        return INSTANCE;
    }

    /** Background executor for disk and network work. */
    @NonNull
    public Executor io() {
        return io;
    }

    /** Executor that posts to the main thread. */
    @NonNull
    public Executor main() {
        return main;
    }
}
