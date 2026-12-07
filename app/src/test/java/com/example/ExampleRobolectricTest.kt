package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.example.data.SafStorageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Inkora", appName)
    }

    @Test
    fun `sanitize session name strips invalid filename characters`() {
        assertEquals("Lecture_04", SafStorageHelper.sanitizeSessionName("  Lecture/04  "))
        assertEquals("Physics_Notes", SafStorageHelper.sanitizeSessionName("Physics:Notes"))
        assertEquals("Default", SafStorageHelper.sanitizeSessionName("   ...  "))
    }

    @Test
    fun `format tree uri display path extracts readable path`() {
        val treeUri = DocumentsContract.buildTreeDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Documents/StudyNotes"
        )
        assertEquals("Internal / Documents / StudyNotes", SafStorageHelper.formatTreeUriDisplayPath(treeUri))
    }

    @Test
    fun `app is non-launcher with no launcher activities`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(context.packageName)
        }
        val activities = context.packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        assertTrue("Expected no launcher activities for non-launcher app", activities.isEmpty())
    }

    @Test
    fun `quick settings tile service is declared`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tileIntent = Intent("android.service.quicksettings.action.QS_TILE").apply {
            setPackage(context.packageName)
        }
        val services = context.packageManager.queryIntentServices(tileIntent, 0)
        assertFalse("Expected ScreenshotTileService to be registered", services.isEmpty())
    }

    @Test
    fun `accessibility service is declared and adb setup command targets correct component`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val a11yIntent = Intent("android.accessibilityservice.AccessibilityService").apply {
            setPackage(context.packageName)
        }
        val services = context.packageManager.queryIntentServices(a11yIntent, 0)
        assertFalse("Expected SnapEdgeAccessibilityService to be registered", services.isEmpty())

        val cmd = com.example.service.SnapEdgeAccessibilityService.buildAdbOneTimeCommand(context)
        assertTrue(cmd.contains(context.packageName))
        assertTrue(cmd.contains("SnapEdgeAccessibilityService"))
        assertTrue(cmd.contains("ACCESS_RESTRICTED_SETTINGS allow"))
    }

    @Test
    fun `sequential filename formats padded count and chosen format extension`() {
        assertEquals(
            "Physics_Notes_001.png",
            SafStorageHelper.buildSequentialFileName("Physics Notes", 1, com.example.data.CaptureFormat.PNG)
        )
        assertEquals(
            "Lecture_04_012.webp",
            SafStorageHelper.buildSequentialFileName("Lecture/04", 12, com.example.data.CaptureFormat.WEBP)
        )
        assertEquals(
            "Default_105.jpg",
            SafStorageHelper.buildSequentialFileName("   ", 105, com.example.data.CaptureFormat.JPG)
        )
    }

    @Test
    fun `screen lock observer hides on screen off or locked screen on and restores on unlock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        val shadowKeyguard = org.robolectric.Shadows.shadowOf(keyguardManager)

        val states = mutableListOf<Boolean>()
        val observer = com.example.service.ScreenLockObserver(context) { isLocked ->
            states.add(isLocked)
        }
        observer.register()
        try {
            shadowKeyguard.setKeyguardLocked(true)
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            shadowKeyguard.setKeyguardLocked(false)
            context.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(listOf(true, true, false), states)
        } finally {
            observer.unregister()
        }
    }

    @Test
    fun `gallery image item aspect ratio preserves original proportions and guards extremes`() {
        val dummyUri = android.net.Uri.parse("content://com.example/test.png")
        val portrait = com.example.data.GalleryImageItem(dummyUri, "p.png", 1080, 2400, 1L)
        val landscape = com.example.data.GalleryImageItem(dummyUri, "l.png", 1920, 1080, 1L)
        val zeroDims = com.example.data.GalleryImageItem(dummyUri, "z.png", 0, 0, 1L)
        val extremeWide = com.example.data.GalleryImageItem(dummyUri, "w.png", 5000, 100, 1L)

        assertEquals(1080f / 2400f, portrait.aspectRatio, 0.001f)
        assertEquals(1920f / 1080f, landscape.aspectRatio, 0.001f)
        assertEquals(0.5625f, zeroDims.aspectRatio, 0.001f)
        assertEquals(4.5f, extremeWide.aspectRatio, 0.001f)
    }
}
