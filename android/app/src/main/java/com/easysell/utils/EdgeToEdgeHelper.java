package com.easysell.utils;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.WeakHashMap;

/**
 * Centralized SDK 36 edge-to-edge and WindowInsets helper.
 *
 * <p>Call {@link #enableLight}, {@link #enableBrandHeader}, or {@link #enableDarkMedia}
 * BEFORE {@code setContentView(...)}, then apply inset listeners to top app bars, scrollable
 * containers, floating action buttons, or sticky bottom bars.
 */
public final class EdgeToEdgeHelper {

    private static final WeakHashMap<View, InsetState> VIEW_STATES = new WeakHashMap<>();

    private EdgeToEdgeHelper() {
    }

    /**
     * Enables edge-to-edge with automatic light/dark status bar and navigation bar icons
     * over transparent system bars (adapts cleanly to Light and Night modes).
     * Call before {@code setContentView}.
     */
    public static void enableLight(@NonNull ComponentActivity activity) {
        EdgeToEdge.enable(
                activity,
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        );
    }

    /**
     * Enables edge-to-edge with light (white) status bar icons over a dark/brand gradient
     * header and automatic light/dark navigation bar icons over the bottom surface.
     * Call before {@code setContentView}.
     */
    public static void enableBrandHeader(@NonNull ComponentActivity activity) {
        EdgeToEdge.enable(
                activity,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        );
    }

    /**
     * Enables edge-to-edge with light (white) status bar and navigation bar icons
     * over a dark media viewer background. Call before {@code setContentView}.
     */
    public static void enableDarkMedia(@NonNull ComponentActivity activity) {
        EdgeToEdge.enable(
                activity,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT)
        );
    }

    /**
     * Applies top, left, and right {@code systemBars() | displayCutout()} insets as padding
     * while preserving initial padding.
     */
    public static void applyTopInsetPadding(@NonNull View view) {
        InsetState state = getOrCreateState(view);
        state.padTop = true;
        attachListener(view, state);
    }

    /**
     * Applies bottom, left, and right {@code systemBars() | displayCutout()} insets as padding
     * while preserving initial padding.
     */
    public static void applyBottomInsetPadding(@NonNull View view) {
        InsetState state = getOrCreateState(view);
        state.padBottom = true;
        attachListener(view, state);
    }

    /**
     * Applies bottom and horizontal {@code systemBars() | displayCutout()} insets as margins
     * (using RTL-aware start/end margins) while preserving initial margins.
     */
    public static void applyBottomInsetMargin(@NonNull View view) {
        InsetState state = getOrCreateState(view);
        state.captureInitialMargins(view);
        state.marginBottom = true;
        attachListener(view, state);
    }

    /**
     * Applies top and trailing horizontal {@code systemBars() | displayCutout()} insets as margins
     * (RTL-aware {@code marginEnd}) while preserving initial margins.
     */
    public static void applyTopInsetMargin(@NonNull View view) {
        InsetState state = getOrCreateState(view);
        state.captureInitialMargins(view);
        state.marginTop = true;
        attachListener(view, state);
    }

    /**
     * Applies {@code max(systemBars().bottom, ime().bottom)} as bottom padding and
     * {@code systemBars() | displayCutout()} as horizontal padding while preserving initial padding.
     */
    public static void applyImeAndBottomInsetPadding(@NonNull View view) {
        InsetState state = getOrCreateState(view);
        state.padImeBottom = true;
        attachListener(view, state);
    }

    private static InsetState getOrCreateState(@NonNull View view) {
        InsetState state = VIEW_STATES.get(view);
        if (state == null) {
            state = new InsetState(
                    view.isPaddingRelative(),
                    view.getPaddingStart(),
                    view.getPaddingEnd(),
                    view.getPaddingLeft(),
                    view.getPaddingTop(),
                    view.getPaddingRight(),
                    view.getPaddingBottom()
            );
            VIEW_STATES.put(view, state);
        }
        return state;
    }

    private static void attachListener(@NonNull View view, @NonNull InsetState state) {
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            if (state.padTop || state.padBottom || state.padImeBottom) {
                int padTop = state.initialPadTop + (state.padTop ? sysBars.top : 0);
                int padBottom;
                if (state.padImeBottom) {
                    padBottom = state.initialPadBottom + Math.max(sysBars.bottom, ime.bottom);
                } else if (state.padBottom) {
                    padBottom = state.initialPadBottom + sysBars.bottom;
                } else {
                    padBottom = state.initialPadBottom;
                }

                if (state.isPaddingRelative) {
                    boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
                    int leadingInset = isRtl ? sysBars.right : sysBars.left;
                    int trailingInset = isRtl ? sysBars.left : sysBars.right;
                    int padStart = state.initialPadStart + leadingInset;
                    int padEnd = state.initialPadEnd + trailingInset;

                    if (v.getPaddingStart() != padStart
                            || v.getPaddingTop() != padTop
                            || v.getPaddingEnd() != padEnd
                            || v.getPaddingBottom() != padBottom) {
                        v.setPaddingRelative(padStart, padTop, padEnd, padBottom);
                    }
                } else {
                    int padLeft = state.initialPadLeft + sysBars.left;
                    int padRight = state.initialPadRight + sysBars.right;

                    if (v.getPaddingLeft() != padLeft
                            || v.getPaddingTop() != padTop
                            || v.getPaddingRight() != padRight
                            || v.getPaddingBottom() != padBottom) {
                        v.setPadding(padLeft, padTop, padRight, padBottom);
                    }
                }
            }

            if ((state.marginTop || state.marginBottom)
                    && v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                state.captureInitialMargins(v);
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
                int leadingInset = isRtl ? sysBars.right : sysBars.left;
                int trailingInset = isRtl ? sysBars.left : sysBars.right;

                int startMargin = state.initialMarginStart + (state.marginBottom ? leadingInset : 0);
                int topMargin = state.initialMarginTop + (state.marginTop ? sysBars.top : 0);
                int endMargin = state.initialMarginEnd
                        + ((state.marginBottom || state.marginTop) ? trailingInset : 0);
                int bottomMargin = state.initialMarginBottom + (state.marginBottom ? sysBars.bottom : 0);

                if (lp.getMarginStart() != startMargin
                        || lp.topMargin != topMargin
                        || lp.getMarginEnd() != endMargin
                        || lp.bottomMargin != bottomMargin) {
                    lp.setMarginStart(startMargin);
                    lp.topMargin = topMargin;
                    lp.setMarginEnd(endMargin);
                    lp.bottomMargin = bottomMargin;
                    v.setLayoutParams(lp);
                }
            }

            // Return insets unconsumed so sibling views also receive system bar insets
            return windowInsets;
        });

        if (view.isAttachedToWindow()) {
            ViewCompat.requestApplyInsets(view);
        } else if (!state.attachListenerRegistered) {
            state.attachListenerRegistered = true;
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                    v.removeOnAttachStateChangeListener(this);
                    state.attachListenerRegistered = false;
                    ViewCompat.requestApplyInsets(v);
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                }
            });
        }
    }

    private static final class InsetState {
        final boolean isPaddingRelative;
        final int initialPadStart;
        final int initialPadEnd;
        final int initialPadLeft;
        final int initialPadTop;
        final int initialPadRight;
        final int initialPadBottom;

        boolean marginsCaptured;
        int initialMarginStart;
        int initialMarginTop;
        int initialMarginEnd;
        int initialMarginBottom;

        boolean padTop;
        boolean padBottom;
        boolean padImeBottom;
        boolean marginTop;
        boolean marginBottom;
        boolean attachListenerRegistered;

        InsetState(boolean isPaddingRelative, int padStart, int padEnd, int padLeft, int padTop, int padRight, int padBottom) {
            this.isPaddingRelative = isPaddingRelative;
            this.initialPadStart = padStart;
            this.initialPadEnd = padEnd;
            this.initialPadLeft = padLeft;
            this.initialPadTop = padTop;
            this.initialPadRight = padRight;
            this.initialPadBottom = padBottom;
        }

        void captureInitialMargins(@NonNull View view) {
            if (!marginsCaptured && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
                initialMarginStart = lp.getMarginStart();
                initialMarginTop = lp.topMargin;
                initialMarginEnd = lp.getMarginEnd();
                initialMarginBottom = lp.bottomMargin;
                marginsCaptured = true;
            }
        }
    }
}
