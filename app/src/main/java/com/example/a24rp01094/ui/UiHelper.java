package com.example.a24rp01094.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.a24rp01094.R;
import com.example.a24rp01094.model.PrintJob;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Shared UI helpers for edge-to-edge padding, automatic keyboard scrolling,
 * and consistent job status styling.
 */
public final class UiHelper {
    private UiHelper() {}

    public static final String PASSWORD_ERROR =
            "Password must be 8-16 characters, contain only letters and numbers with at least one special character";

    public static boolean isValidPassword(String password) {
        return password != null
                && password.matches("^(?=.*[^a-zA-Z0-9])[a-zA-Z0-9\\p{Punct}]{8,16}$");
    }

    public static void applyRootInsets(AppCompatActivity activity, int rootViewId) {
        View root = activity.findViewById(rootViewId);
        if (root == null) return;

        ScrollView scrollView = findScrollView(root);
        if (scrollView != null) {
            scrollView.setClipToPadding(false);
        }

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime()
            );
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            if (insets.isVisible(WindowInsetsCompat.Type.ime())) {
                v.post(() -> ensureFocusedVisible(activity, scrollView));
                v.postDelayed(() -> ensureFocusedVisible(activity, scrollView), 160);
            }
            return insets;
        });

        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (newFocus instanceof EditText) {
                WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(root);
                if (rootInsets != null && rootInsets.isVisible(WindowInsetsCompat.Type.ime())) {
                    root.post(() -> ensureFocusedVisible(activity, scrollView));
                    root.postDelayed(() -> ensureFocusedVisible(activity, scrollView), 160);
                }
            }
        });
    }

    private static ScrollView findScrollView(View view) {
        if (view instanceof ScrollView) {
            return (ScrollView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void ensureFocusedVisible(AppCompatActivity activity, ScrollView fallbackScroll) {
        View focused = activity.getCurrentFocus();
        if (focused == null) return;

        ScrollView targetScroll = fallbackScroll;
        ViewParent p = focused.getParent();
        while (p != null) {
            if (p instanceof ScrollView) {
                targetScroll = (ScrollView) p;
                break;
            }
            p = p.getParent();
        }
        if (targetScroll == null) return;

        // Scroll around the enclosing TextInputLayout if present, otherwise the EditText itself
        View anchor = focused;
        ViewParent fp = focused.getParent();
        while (fp instanceof View && fp != targetScroll) {
            if (fp instanceof TextInputLayout) {
                anchor = (View) fp;
                break;
            }
            fp = fp.getParent();
        }

        int visibleHeight = targetScroll.getHeight()
                - targetScroll.getPaddingTop()
                - targetScroll.getPaddingBottom();
        if (visibleHeight <= 0) return;

        Rect rect = new Rect();
        anchor.getDrawingRect(rect);
        targetScroll.offsetDescendantRectToMyCoords(anchor, rect);

        int extraBottomPx = (int) (72 * activity.getResources().getDisplayMetrics().density);
        int extraTopPx = (int) (16 * activity.getResources().getDisplayMetrics().density);
        int currentScrollY = targetScroll.getScrollY();

        if (rect.bottom + extraBottomPx > currentScrollY + visibleHeight) {
            int targetY = (rect.bottom + extraBottomPx) - visibleHeight;
            targetScroll.smoothScrollTo(0, Math.max(0, targetY));
        } else if (rect.top - extraTopPx < currentScrollY) {
            targetScroll.smoothScrollTo(0, Math.max(0, rect.top - extraTopPx));
        }
    }

    public static void hideKeyboard(AppCompatActivity activity) {
        if (activity == null) return;
        View current = activity.getCurrentFocus();
        if (current == null) {
            current = activity.findViewById(android.R.id.content);
        }
        if (current != null) {
            current.clearFocus();
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(current.getWindowToken(), 0);
            }
        }
    }

    public static Bitmap toGrayscale(Bitmap src) {
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint();
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0f);
        paint.setColorFilter(new ColorMatrixColorFilter(cm));
        canvas.drawBitmap(src, 0f, 0f, paint);
        return out;
    }

    public static void styleStatusBadge(Context context, TextView badge, PrintJob job) {
        int bgColor;
        int fgColor;
        if (job.isCancelled || "cancelled".equals(job.displayStatus)) {
            bgColor = R.color.status_cancelled_bg;
            fgColor = R.color.status_cancelled_fg;
        } else if (job.isReady()) {
            bgColor = R.color.status_ready_bg;
            fgColor = R.color.status_ready_fg;
        } else if (job.isInProgress()) {
            bgColor = R.color.status_progress_bg;
            fgColor = R.color.status_progress_fg;
        } else {
            bgColor = R.color.status_pending_bg;
            fgColor = R.color.status_pending_fg;
        }
        badge.setText(job.getStatusLabel());
        badge.setTextColor(ContextCompat.getColor(context, fgColor));
        badge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, bgColor)));
    }

    public static void stylePipelineBars(Context context, PrintJob job,
                                         View step1, View step2, View step3) {
        int inactive = ContextCompat.getColor(context, R.color.border_hairline);
        int pendingColor = ContextCompat.getColor(context, R.color.status_pending_fg);
        int progressColor = ContextCompat.getColor(context, R.color.status_progress_fg);
        int readyColor = ContextCompat.getColor(context, R.color.status_ready_fg);

        if (job.isReady()) {
            step1.setBackgroundColor(readyColor);
            step2.setBackgroundColor(readyColor);
            step3.setBackgroundColor(readyColor);
        } else if (job.isInProgress()) {
            step1.setBackgroundColor(progressColor);
            step2.setBackgroundColor(progressColor);
            step3.setBackgroundColor(inactive);
        } else {
            step1.setBackgroundColor(pendingColor);
            step2.setBackgroundColor(inactive);
            step3.setBackgroundColor(inactive);
        }
    }
}
