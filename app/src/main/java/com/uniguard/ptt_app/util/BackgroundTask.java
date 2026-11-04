package com.uniguard.ptt_app.util;

import androidx.annotation.Nullable;

import java.util.concurrent.Executor;

/**
 * A small replacement for the deprecated {@code AsyncTask}: {@link #doInBackground} runs on a
 * background executor, the other callbacks on the main thread. Supports cancel (with interrupt),
 * like the original. Prefer plain {@link AppExecutors} for new code; this exists so the older
 * task classes keep their shape.
 */
public abstract class BackgroundTask<Params, Result> {
    private volatile boolean mCancelled;
    @Nullable
    private volatile Thread mRunner;

    /** Runs on the calling (main) thread before the work starts. */
    protected void onPreExecute() {
    }

    /** Runs on a background thread. */
    @SuppressWarnings("unchecked")
    protected abstract Result doInBackground(Params... params);

    /** Runs on the main thread with the result, unless the task was cancelled. */
    protected void onPostExecute(@Nullable Result result) {
    }

    /** Runs on the main thread instead of {@link #onPostExecute} if the task was cancelled. */
    protected void onCancelled() {
    }

    public final boolean isCancelled() {
        return mCancelled;
    }

    /** Marks the task cancelled and, if asked, interrupts the thread that is running it. */
    public final boolean cancel(boolean mayInterruptIfRunning) {
        mCancelled = true;
        Thread runner = mRunner;
        if (mayInterruptIfRunning && runner != null) {
            runner.interrupt();
        }
        return true;
    }

    @SafeVarargs
    public final BackgroundTask<Params, Result> execute(Params... params) {
        return executeOnExecutor(AppExecutors.get().io(), params);
    }

    @SafeVarargs
    public final BackgroundTask<Params, Result> executeOnExecutor(Executor executor, Params... params) {
        onPreExecute();
        executor.execute(() -> {
            mRunner = Thread.currentThread();
            Result result = null;
            try {
                if (!mCancelled) {
                    result = doInBackground(params);
                }
            } finally {
                mRunner = null;
                Thread.interrupted(); // never leak our interrupt into a pooled thread
            }
            final Result finalResult = result;
            AppExecutors.get().main().execute(() -> {
                if (mCancelled) {
                    onCancelled();
                } else {
                    onPostExecute(finalResult);
                }
            });
        });
        return this;
    }
}
