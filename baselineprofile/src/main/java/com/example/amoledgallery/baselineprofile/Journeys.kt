package com.example.amoledgallery.baselineprofile

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.provider.MediaStore
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/** The release build's application id (the Kotlin namespace differs). */
const val TARGET_PACKAGE = "com.prismgallery.app"

private const val PHOTO_FOLDER = "Pictures/PrismProfile/"
private const val PHOTO_COUNT = 48
private const val DAY_MS = 24L * 60 * 60 * 1000

private val PICTURES_TAB = Pattern.compile("Photos|Pictures|Library")
private val ALBUMS_TAB = Pattern.compile("Albums|Collections")
private val MENU_TAB = Pattern.compile("Menu")

/**
 * Puts [PHOTO_COUNT] generated photos, spread over several days, on the emulator once, so the grid, the date
 * headers, the viewer and the albums have something to show. Counted through the shell, which sees every file,
 * so a reinstalled test app doesn't add them a second time.
 */
fun seedPhotos() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val existing = instrumentation.uiAutomation
        .executeShellCommand(
            "content query --uri content://media/external/images/media --projection _id " +
                "--where \"relative_path='$PHOTO_FOLDER'\""
        )
        .let { pfd -> android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() } }
        .lines().count { it.startsWith("Row:") }
    if (existing >= PHOTO_COUNT) return

    val resolver = instrumentation.context.contentResolver
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val now = System.currentTimeMillis()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in existing until PHOTO_COUNT) {
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val hue = (i * 37f) % 360f
        paint.shader = LinearGradient(
            0f, 0f, 1200f, 1600f,
            Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.9f)),
            Color.HSVToColor(floatArrayOf((hue + 120f) % 360f, 0.8f, 0.4f)),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, 1200f, 1600f, paint)
        paint.shader = null
        paint.color = Color.argb(150, 255, 255, 255)
        canvas.drawCircle(300f + (i % 5) * 150f, 500f + (i % 7) * 120f, 180f, paint)

        val taken = now - (i / 6) * DAY_MS - i * 60_000L
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "profile_%02d.jpg".format(i))
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, PHOTO_FOLDER)
            put(MediaStore.Images.Media.DATE_TAKEN, taken)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: continue
        resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        bitmap.recycle()
    }
}

/** Grants photo and video access, so the app opens straight onto the grid instead of the permission screen. */
fun MacrobenchmarkScope.grantMediaAccess() {
    for (permission in listOf(
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_EXTERNAL_STORAGE",
    )) {
        device.executeShellCommand("pm grant $packageName $permission")
    }
}

/** Waits until the main screen with its tab bar is showing. */
fun MacrobenchmarkScope.waitForGrid() {
    device.wait(Until.hasObject(By.text(ALBUMS_TAB)), 10_000)
    device.waitForIdle()
}

/** Flings the photo grid down and back up. */
fun MacrobenchmarkScope.scrollGrid(times: Int = 3) {
    val x = device.displayWidth / 2
    val low = device.displayHeight * 3 / 4
    val high = device.displayHeight / 4
    repeat(times) { device.swipe(x, low, x, high, 12); device.waitForIdle() }
    repeat(times) { device.swipe(x, high, x, low, 12); device.waitForIdle() }
}

/**
 * The everyday path recorded into the profile: the grid, scrolling, opening a photo and swiping to the next,
 * the albums, one album, and the menu. Each step is optional, so a changed layout records less instead of failing.
 */
fun MacrobenchmarkScope.browse() {
    waitForGrid()
    scrollGrid()

    // Open a photo from the grid, swipe to the next two, and go back.
    device.click(device.displayWidth / 4, device.displayHeight * 2 / 5)
    device.waitForIdle()
    Thread.sleep(800)
    if (!device.hasObject(By.text(ALBUMS_TAB))) {
        val y = device.displayHeight / 2
        repeat(2) {
            device.swipe(device.displayWidth * 4 / 5, y, device.displayWidth / 5, y, 10)
            device.waitForIdle()
        }
        device.pressBack()
        waitForGrid()
    }

    // The albums, one album, and back.
    device.findObject(By.text(ALBUMS_TAB))?.click()
    device.waitForIdle()
    Thread.sleep(500)
    device.click(device.displayWidth / 4, device.displayHeight * 2 / 5)
    device.waitForIdle()
    Thread.sleep(500)
    if (!device.hasObject(By.text(ALBUMS_TAB))) {
        scrollGrid(times = 1)
        device.pressBack()
        waitForGrid()
    }

    // The menu, then back to the photos.
    device.findObject(By.text(MENU_TAB))?.click()
    device.waitForIdle()
    Thread.sleep(500)
    device.findObject(By.text(PICTURES_TAB))?.click()
    device.waitForIdle()
}
