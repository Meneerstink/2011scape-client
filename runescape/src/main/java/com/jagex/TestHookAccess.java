package com.jagex;

import com.jagex.graphics.Toolkit;

/**
 * ZWART-SCHERM-1712 / TESTHOOK-RELEASE-1712 (17-12): the player jar leaves {@link TestHook} out (client/build.gradle.kts
 * jar excludes), so any direct call to it there throws NoClassDefFoundError - the 16-12 client crashed on
 * TestHook.START_LOW while loading (black screen, no login). Every caller outside the test classes goes through here:
 * TestHook is only touched when it was asked for (-Drsps.testHook) AND is present in this build. Same rule as the
 * default-package {@code RspsTestBridge}; this one exists because com.jagex classes cannot import the default package.
 */
public final class TestHookAccess {

    /** The test hook was asked for (-Drsps.testHook) AND is present in this build. */
    public static final boolean ENABLED = System.getProperty("rsps.testHook") != null && present();

    private TestHookAccess() {
    }

    private static boolean present() {
        try {
            Class.forName("com.jagex.TestHook", false, TestHookAccess.class.getClassLoader());
            return true;
        } catch (Throwable missing) {
            return false;
        }
    }

    /** Test client started on LOW detail (TestHook.START_LOW); always false in the player jar. */
    public static boolean startLow() {
        return ENABLED && TestHook.START_LOW;
    }

    /** Test-only switch 'stretch linear'; always false in the player jar. */
    public static boolean linearStretchForTest() {
        return ENABLED && TestHook.linearStretchForTest();
    }

    public static void afterD3dPresent(Toolkit toolkit, int width, int height) {
        if (ENABLED) {
            TestHook.afterD3dPresent(toolkit, width, height);
        }
    }

    public static void afterGlPresent(int width, int height) {
        if (ENABLED) {
            TestHook.afterGlPresent(width, height);
        }
    }

    /** The answer the test hook queued for the next text/yes-no question (taken once); null in the player jar. */
    public static String takeDialogAnswer() {
        if (!ENABLED) {
            return null;
        }
        String answer = TestHook.dialogAnswer;
        if (answer != null) {
            TestHook.dialogAnswer = null;
        }
        return answer;
    }
}
