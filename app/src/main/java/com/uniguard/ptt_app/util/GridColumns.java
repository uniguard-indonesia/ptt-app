package com.uniguard.ptt_app.util;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/** Gives a RecyclerView as many equal-width columns as fit (like GridView's auto_fit). */
public final class GridColumns {
    private GridColumns() {
    }

    public static void apply(@NonNull RecyclerView list, int columnWidthDp) {
        final float density = list.getResources().getDisplayMetrics().density;
        final int columnWidthPx = Math.round(columnWidthDp * density);
        final GridLayoutManager manager = new GridLayoutManager(list.getContext(), 1);
        list.setLayoutManager(manager);
        list.addOnLayoutChangeListener((View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) -> {
            int width = r - l - v.getPaddingLeft() - v.getPaddingRight();
            int spans = Math.max(1, width / columnWidthPx);
            if (spans != manager.getSpanCount()) {
                manager.setSpanCount(spans);
            }
        });
    }
}
