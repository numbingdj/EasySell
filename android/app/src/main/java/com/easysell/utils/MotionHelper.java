package com.easysell.utils;

import android.animation.Animator;
import android.animation.AnimatorInflater;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityOptionsCompat;
import androidx.core.view.animation.PathInterpolatorCompat;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.R;

import java.text.NumberFormat;
import java.util.WeakHashMap;

/**
 * Purposeful, Reduce-Motion-compliant animation helpers for EasySell.
 *
 * <p>All transitions are non-blocking: navigation, dialogs, and network calls must never
 * wait on animation listeners, and every helper snaps cleanly to its settled state when
 * system animations are disabled.
 */
public final class MotionHelper {

    private static final int DURATION_ENTER_MS = 200;
    private static final int DURATION_EXIT_MS = 150;
    private static final int DURATION_EXPAND_MS = 220;
    private static final int DURATION_PROGRESS_MS = 320;
    private static final int DURATION_COUNT_MS = 360;
    private static final float REVEAL_OFFSET_DP = 10f;

    private static final Interpolator EASE_OUT_EXPO =
            PathInterpolatorCompat.create(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator SPRING_RELEASE =
            PathInterpolatorCompat.create(0.34f, 1.4f, 0.64f, 1f);
    private static final WeakHashMap<ProgressBar, ObjectAnimator> PROGRESS_ANIMATORS =
            new WeakHashMap<>();
    private static final WeakHashMap<TextView, ValueAnimator> TEXT_COUNT_ANIMATORS =
            new WeakHashMap<>();
    private static final WeakHashMap<View, ObjectAnimator> SHIMMER_ANIMATORS =
            new WeakHashMap<>();

    private MotionHelper() {
    }

    /**
     * Returns {@code true} only when both {@link ValueAnimator#areAnimatorsEnabled()} and
     * {@link Settings.Global#ANIMATOR_DURATION_SCALE} are enabled (&gt; 0).
     */
    public static boolean areAnimationsEnabled(@Nullable Context context) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return false;
        }
        if (context == null) {
            return true;
        }
        try {
            float scale = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
            );
            return scale > 0f;
        } catch (Exception ignored) {
            return true;
        }
    }

    /**
     * Attaches subtle press scale feedback ({@code @animator/press_scale_subtle}) to interactive
     * cards or buttons, or clears it when Reduce Motion is active.
     */
    public static void applyPressFeedback(@NonNull View... views) {
        for (View view : views) {
            if (view == null) {
                continue;
            }
            if (!areAnimationsEnabled(view.getContext())) {
                view.setStateListAnimator(null);
                continue;
            }
            StateListAnimator animator = AnimatorInflater.loadStateListAnimator(
                    view.getContext(),
                    R.animator.press_scale_subtle
            );
            view.setStateListAnimator(animator);
        }
    }

    /**
     * Cancel-safe crossfade between {@code viewToShow} and {@code viewToHide}.
     * No-ops cleanly if {@code viewToShow} is already visible at full alpha and
     * {@code viewToHide} is already {@link View#GONE}.
     */
    public static void crossfade(@Nullable View viewToShow, @Nullable View viewToHide) {
        if (viewToShow != null) {
            viewToShow.animate().setListener(null).cancel();
        }
        if (viewToHide != null) {
            viewToHide.animate().setListener(null).cancel();
        }

        boolean showSettled = viewToShow == null
                || (viewToShow.getVisibility() == View.VISIBLE && viewToShow.getAlpha() >= 0.999f);
        boolean hideSettled = viewToHide == null
                || viewToHide.getVisibility() == View.GONE;
        if (showSettled && hideSettled) {
            return;
        }

        Context context = viewToShow != null
                ? viewToShow.getContext()
                : (viewToHide != null ? viewToHide.getContext() : null);

        if (!areAnimationsEnabled(context)) {
            if (viewToShow != null) {
                viewToShow.setAlpha(1f);
                viewToShow.setVisibility(View.VISIBLE);
            }
            if (viewToHide != null) {
                viewToHide.setVisibility(View.GONE);
                viewToHide.setAlpha(1f);
            }
            return;
        }

        if (viewToShow != null) {
            boolean alreadyFull = viewToShow.getVisibility() == View.VISIBLE
                    && viewToShow.getAlpha() >= 0.999f;
            if (!alreadyFull) {
                if (viewToShow.getVisibility() != View.VISIBLE) {
                    viewToShow.setAlpha(0f);
                    viewToShow.setVisibility(View.VISIBLE);
                }
                viewToShow.animate()
                        .alpha(1f)
                        .setDuration(DURATION_ENTER_MS)
                        .setInterpolator(EASE_OUT_EXPO)
                        .setListener(new AnimatorListenerAdapter() {
                            private boolean cancelled;

                            @Override
                            public void onAnimationCancel(Animator animation) {
                                cancelled = true;
                            }

                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!cancelled) {
                                    viewToShow.setAlpha(1f);
                                }
                                viewToShow.animate().setListener(null);
                            }
                        })
                        .start();
            }
        }

        if (viewToHide != null) {
            if (viewToHide.getVisibility() == View.VISIBLE) {
                viewToHide.animate()
                        .alpha(0f)
                        .setDuration(DURATION_EXIT_MS)
                        .setInterpolator(EASE_OUT_EXPO)
                        .setListener(new AnimatorListenerAdapter() {
                            private boolean cancelled;

                            @Override
                            public void onAnimationCancel(Animator animation) {
                                cancelled = true;
                            }

                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!cancelled) {
                                    viewToHide.setVisibility(View.GONE);
                                    viewToHide.setAlpha(1f);
                                }
                                viewToHide.animate().setListener(null);
                            }
                        })
                        .start();
            } else {
                viewToHide.setVisibility(View.GONE);
                viewToHide.setAlpha(1f);
            }
        }
    }

    /**
     * Subtle 180ms fade + 8dp vertical rise that never blocks input or leaves a view invisible
     * on cancellation or reduced motion.
     */
    public static void revealView(@Nullable View view, int delayMs) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setVisibility(View.VISIBLE);
            return;
        }

        float offsetPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                REVEAL_OFFSET_DP,
                view.getResources().getDisplayMetrics()
        );
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        view.setScaleX(0.985f);
        view.setScaleY(0.985f);
        view.setVisibility(View.VISIBLE);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(Math.max(0, delayMs))
                .setDuration(DURATION_ENTER_MS)
                .setInterpolator(EASE_OUT_EXPO)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationCancel(Animator animation) {
                        view.setAlpha(1f);
                        view.setTranslationY(0f);
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                    }

                    @Override
                    public void onAnimationEnd(Animator animation) {
                        view.setAlpha(1f);
                        view.setTranslationY(0f);
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                        view.animate().setListener(null);
                    }
                })
                .start();
    }

    /**
     * Animates an accordion expand/collapse transition and rotates its chevron indicator.
     */
    public static void animateExpandCollapse(
            @Nullable View content,
            @Nullable View chevron,
            boolean expand
    ) {
        Context context = content != null
                ? content.getContext()
                : (chevron != null ? chevron.getContext() : null);

        boolean animationsEnabled = areAnimationsEnabled(context);

        if (chevron != null) {
            chevron.animate().cancel();
            float targetRotation = expand ? 180f : 0f;
            if (animationsEnabled) {
                chevron.animate()
                        .rotation(targetRotation)
                        .setDuration(DURATION_EXPAND_MS)
                        .setInterpolator(EASE_OUT_EXPO)
                        .setListener(null)
                        .start();
            } else {
                chevron.setRotation(targetRotation);
            }
        }

        if (content != null) {
            if (animationsEnabled && content.getParent() instanceof ViewGroup && content.isLaidOut()) {
                AutoTransition transition = new AutoTransition();
                transition.setDuration(DURATION_EXPAND_MS);
                transition.setInterpolator(EASE_OUT_EXPO);
                TransitionManager.beginDelayedTransition((ViewGroup) content.getParent(), transition);
            }
            content.setVisibility(expand ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Smoothly animates a {@link ProgressBar}'s progress value, or snaps immediately under Reduce Motion.
     */
    public static void animateProgress(@Nullable ProgressBar bar, int targetProgress) {
        if (bar == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(bar.getMax(), targetProgress));
        ObjectAnimator existing = PROGRESS_ANIMATORS.remove(bar);
        if (existing != null) {
            existing.cancel();
        }
        if (!areAnimationsEnabled(bar.getContext()) || bar.getProgress() == clamped) {
            bar.setProgress(clamped);
            return;
        }
        ObjectAnimator animator = ObjectAnimator.ofInt(bar, "progress", bar.getProgress(), clamped);
        animator.setDuration(DURATION_PROGRESS_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        PROGRESS_ANIMATORS.put(bar, animator);
        animator.start();
    }

    /**
     * Configures crisp, fast {@link DefaultItemAnimator} timings on a {@link RecyclerView},
     * or disables item animations when Reduce Motion is active.
     */
    public static void configureRecyclerItemAnimator(@Nullable RecyclerView recyclerView) {
        if (recyclerView == null) {
            return;
        }
        if (!areAnimationsEnabled(recyclerView.getContext())) {
            recyclerView.setItemAnimator(null);
            return;
        }
        DefaultItemAnimator animator = new DefaultItemAnimator();
        animator.setAddDuration(180);
        animator.setRemoveDuration(150);
        animator.setMoveDuration(200);
        animator.setChangeDuration(180);
        recyclerView.setItemAnimator(animator);
    }

    /**
     * Starts an activity using the theme's {@code android:windowAnimationStyle} transitions
     * without blocking navigation.
     */
    public static void startActivityTransition(@Nullable Activity activity, @Nullable Intent intent) {
        if (activity == null || intent == null) {
            return;
        }
        activity.startActivity(intent);
    }

    /**
     * Triggers light tactile haptic feedback for everyday taps, toggles, and selections.
     */
    public static void hapticTap(@Nullable View view) {
        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    /**
     * Triggers confirmation haptic feedback for completed copies, saves, or status updates.
     */
    public static void hapticConfirm(@Nullable View view) {
        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        }
    }

    /**
     * Triggers rejection haptic feedback for validation errors.
     */
    public static void hapticReject(@Nullable View view) {
        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT);
        }
    }

    /**
     * Brief spring pop + confirmation haptic for actions like copying a link or toggling a chip.
     */
    public static void animateConfirmPop(@Nullable View view) {
        if (view == null) {
            return;
        }
        hapticConfirm(view);
        if (!areAnimationsEnabled(view.getContext())) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.animate().cancel();
        view.setScaleX(0.88f);
        view.setScaleY(0.88f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220)
                .setInterpolator(SPRING_RELEASE)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationCancel(Animator animation) {
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                    }

                    @Override
                    public void onAnimationEnd(Animator animation) {
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                        view.animate().setListener(null);
                    }
                })
                .start();
    }

    /**
     * Gentle damped horizontal shake + reject haptic on form validation errors, or haptic only
     * under Reduce Motion.
     */
    public static void shakeError(@Nullable View view) {
        if (view == null) {
            return;
        }
        hapticReject(view);
        if (!areAnimationsEnabled(view.getContext())) {
            view.setTranslationX(0f);
            return;
        }
        float d10 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 8f, view.getResources().getDisplayMetrics());
        float d6 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5f, view.getResources().getDisplayMetrics());
        float d3 = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2.5f, view.getResources().getDisplayMetrics());
        ObjectAnimator shake = ObjectAnimator.ofFloat(view, "translationX", 0f, -d10, d10, -d6, d6, -d3, d3, 0f);
        shake.setDuration(260);
        shake.setInterpolator(new DecelerateInterpolator());
        shake.start();
    }

    /**
     * Smoothly counts an integer {@link TextView} metric to {@code targetValue} over 360ms,
     * or snaps immediately under Reduce Motion.
     */
    public static void animateIntCount(@Nullable TextView view, int targetValue) {
        if (view == null) {
            return;
        }
        ValueAnimator existing = TEXT_COUNT_ANIMATORS.remove(view);
        if (existing != null) {
            existing.cancel();
        }
        int startValue = 0;
        CharSequence existingText = view.getText();
        if (existingText != null) {
            String digits = existingText.toString().replaceAll("[^0-9-]", "");
            if (!digits.isEmpty() && !"-".equals(digits)) {
                try {
                    startValue = Integer.parseInt(digits);
                } catch (NumberFormatException ignored) {
                    startValue = 0;
                }
            }
        }
        if (!areAnimationsEnabled(view.getContext()) || startValue == targetValue) {
            view.setText(String.valueOf(targetValue));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(startValue, targetValue);
        animator.setDuration(DURATION_COUNT_MS);
        animator.setInterpolator(EASE_OUT_EXPO);
        animator.addUpdateListener(anim -> view.setText(String.valueOf((int) anim.getAnimatedValue())));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setText(String.valueOf(targetValue));
                TEXT_COUNT_ANIMATORS.remove(view);
            }
        });
        TEXT_COUNT_ANIMATORS.put(view, animator);
        animator.start();
    }

    /**
     * Smoothly counts a formatted currency {@link TextView} metric to {@code targetAmount},
     * or snaps immediately under Reduce Motion.
     */
    public static void animateCurrencyCount(
            @Nullable TextView view,
            double targetAmount,
            @NonNull NumberFormat format
    ) {
        if (view == null) {
            return;
        }
        ValueAnimator existing = TEXT_COUNT_ANIMATORS.remove(view);
        if (existing != null) {
            existing.cancel();
        }
        if (!areAnimationsEnabled(view.getContext()) || targetAmount <= 0d) {
            view.setText(format.format(targetAmount));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0f, (float) targetAmount);
        animator.setDuration(DURATION_COUNT_MS);
        animator.setInterpolator(EASE_OUT_EXPO);
        animator.addUpdateListener(anim -> view.setText(format.format((float) anim.getAnimatedValue())));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setText(format.format(targetAmount));
                TEXT_COUNT_ANIMATORS.remove(view);
            }
        });
        TEXT_COUNT_ANIMATORS.put(view, animator);
        animator.start();
    }

    /**
     * Schedules a fast staggered layout entrance on a {@link RecyclerView} when animations are enabled.
     */
    public static void scheduleRecyclerEntrance(@Nullable RecyclerView recyclerView) {
        if (recyclerView == null) {
            return;
        }
        if (!areAnimationsEnabled(recyclerView.getContext())) {
            recyclerView.setLayoutAnimation(null);
            return;
        }
        if (recyclerView.getLayoutAnimation() == null) {
            recyclerView.setLayoutAnimation(AnimationUtils.loadLayoutAnimation(
                    recyclerView.getContext(),
                    R.anim.easysell_layout_animation
            ));
        }
        recyclerView.scheduleLayoutAnimation();
    }

    /**
     * Shows a pulsing skeleton loading container respecting Reduce Motion.
     */
    public static void startShimmer(@Nullable View skeletonRoot) {
        if (skeletonRoot == null) {
            return;
        }
        ObjectAnimator existing = SHIMMER_ANIMATORS.remove(skeletonRoot);
        if (existing != null) {
            existing.cancel();
        }
        skeletonRoot.setVisibility(View.VISIBLE);
        if (!areAnimationsEnabled(skeletonRoot.getContext())) {
            skeletonRoot.setAlpha(0.75f);
            return;
        }
        skeletonRoot.setAlpha(0.45f);
        ObjectAnimator pulse = ObjectAnimator.ofFloat(skeletonRoot, View.ALPHA, 0.45f, 0.92f);
        pulse.setDuration(750);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setInterpolator(new DecelerateInterpolator());
        SHIMMER_ANIMATORS.put(skeletonRoot, pulse);
        pulse.start();
    }

    /**
     * Stops skeleton shimmer cleanly and hides the placeholder container.
     */
    public static void stopShimmer(@Nullable View skeletonRoot) {
        if (skeletonRoot == null) {
            return;
        }
        ObjectAnimator existing = SHIMMER_ANIMATORS.remove(skeletonRoot);
        if (existing != null) {
            existing.cancel();
        }
        skeletonRoot.setAlpha(1f);
        skeletonRoot.setVisibility(View.GONE);
    }

    /**
     * Starts a fullscreen single-image preview with a shared-element transition when animations
     * are enabled and the shared view is attached; otherwise falls back cleanly to standard launch.
     */
    public static void startSharedImageTransition(
            @Nullable Activity activity,
            @Nullable Intent intent,
            @Nullable View sharedView,
            @Nullable String transitionName
    ) {
        if (activity == null || intent == null) {
            return;
        }
        if (areAnimationsEnabled(activity)
                && sharedView != null
                && sharedView.isAttachedToWindow()
                && transitionName != null
                && !transitionName.isEmpty()) {
            ActivityOptionsCompat options = ActivityOptionsCompat.makeSceneTransitionAnimation(
                    activity,
                    sharedView,
                    transitionName
            );
            activity.startActivity(intent, options.toBundle());
        } else {
            activity.startActivity(intent);
        }
    }

    public interface SearchQueryListener {
        void onQueryChanged(@NonNull String query);
    }

    /**
     * Wires a search EditText and clear button to deliver trimmed query updates uniformly.
     */
    public static void bindSearchInput(
            @Nullable android.widget.EditText searchInput,
            @Nullable View clearButton,
            @Nullable CharSequence hint,
            @Nullable SearchQueryListener listener
    ) {
        if (searchInput == null) {
            return;
        }
        if (hint != null) {
            searchInput.setHint(hint);
        }
        if (clearButton != null) {
            clearButton.setOnClickListener(v -> {
                hapticTap(clearButton);
                searchInput.setText("");
            });
        }
        searchInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s != null ? s.toString().trim() : "";
                if (clearButton != null) {
                    clearButton.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                }
                if (listener != null) {
                    listener.onQueryChanged(q);
                }
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
    }
}
