package com.easysell;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.ProgressBar;

import androidx.activity.ComponentActivity;
import androidx.recyclerview.widget.RecyclerView;

import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Pure-JVM contract checks verifying that Foundation UI utility method signatures
 * remain intact across milestones without triggering Android framework static initializers.
 */
public class UiHelperApiContractTest {

    private static Class<?> loadWithoutInit(String className) throws ClassNotFoundException {
        return Class.forName(className, false, UiHelperApiContractTest.class.getClassLoader());
    }

    private static void assertPublicStaticMethod(
            Class<?> target,
            String name,
            Class<?> expectedReturn,
            Class<?>... parameterTypes
    ) throws NoSuchMethodException {
        Method method = target.getDeclaredMethod(name, parameterTypes);
        assertTrue("Expected public modifier on " + name, Modifier.isPublic(method.getModifiers()));
        assertTrue("Expected static modifier on " + name, Modifier.isStatic(method.getModifiers()));
        assertEquals("Unexpected return type on " + name, expectedReturn, method.getReturnType());
    }

    @Test
    public void edgeToEdgeHelper_preservesAllPublicStaticContractMethods() throws Exception {
        Class<?> helper = loadWithoutInit("com.easysell.utils.EdgeToEdgeHelper");

        assertPublicStaticMethod(helper, "enableLight", void.class, ComponentActivity.class);
        assertPublicStaticMethod(helper, "enableBrandHeader", void.class, ComponentActivity.class);
        assertPublicStaticMethod(helper, "enableDarkMedia", void.class, ComponentActivity.class);
        assertPublicStaticMethod(helper, "applyTopInsetPadding", void.class, View.class);
        assertPublicStaticMethod(helper, "applyBottomInsetPadding", void.class, View.class);
        assertPublicStaticMethod(helper, "applyBottomInsetMargin", void.class, View.class);
        assertPublicStaticMethod(helper, "applyTopInsetMargin", void.class, View.class);
        assertPublicStaticMethod(helper, "applyImeAndBottomInsetPadding", void.class, View.class);
    }

    @Test
    public void motionHelper_preservesAllPublicStaticContractMethods() throws Exception {
        Class<?> helper = loadWithoutInit("com.easysell.utils.MotionHelper");

        assertPublicStaticMethod(helper, "areAnimationsEnabled", boolean.class, Context.class);
        assertPublicStaticMethod(helper, "applyPressFeedback", void.class, View[].class);
        assertPublicStaticMethod(helper, "crossfade", void.class, View.class, View.class);
        assertPublicStaticMethod(helper, "revealView", void.class, View.class, int.class);
        assertPublicStaticMethod(helper, "animateExpandCollapse", void.class, View.class, View.class, boolean.class);
        assertPublicStaticMethod(helper, "animateProgress", void.class, ProgressBar.class, int.class);
        assertPublicStaticMethod(helper, "configureRecyclerItemAnimator", void.class, RecyclerView.class);
        assertPublicStaticMethod(helper, "startActivityTransition", void.class, Activity.class, Intent.class);
        assertPublicStaticMethod(
                helper,
                "startSharedImageTransition",
                void.class,
                Activity.class,
                Intent.class,
                View.class,
                String.class
        );
    }
}
