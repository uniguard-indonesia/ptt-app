package com.uniguard.ptt_app.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** One-shot value for LiveData (e.g. a toast): handed out once, then gone. */
public final class Event<T> {
    private final T content;
    private boolean handled;

    public Event(@NonNull T content) {
        this.content = content;
    }

    /** Returns the content the first time, null afterwards. */
    @Nullable
    public T consume() {
        if (handled) {
            return null;
        }
        handled = true;
        return content;
    }
}
