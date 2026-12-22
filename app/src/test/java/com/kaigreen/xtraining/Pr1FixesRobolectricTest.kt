package com.kaigreen.xtraining

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.AppDatabase
import com.kaigreen.xtraining.data.EntryDraftStore
import com.kaigreen.xtraining.data.globe.GymStore
import com.kaigreen.xtraining.data.toEntity
import com.kaigreen.xtraining.data.toModel
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import com.kaigreen.xtraining.ui.XTrainingViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

/**
 * PR 1 Robolectric 测试：
 * - EXIF 1–8 八种方向全部转正，且压缩后不保留 GPS 位置信息
 * - 编辑旧训练时 ON_STOP 立即存回原记录，不写入新训练草稿位，也不会多出重复记录
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class Pr1FixesRobolectricTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun makeUprightQuadrantBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = Paint()
        p.color = Color.RED
        canvas.drawRect(0f, 0f, 40f, 20f, p)       // Top-Left = RED
        p.color = Color.GREEN
        canvas.drawRect(40f, 0f, 80f, 20f, p)      // Top-Right = GREEN
        p.color = Color.BLUE
        canvas.drawRect(0f, 20f, 40f, 40f, p)      // Bottom-Left = BLUE
        p.color = Color.YELLOW
        canvas.drawRect(40f, 20f, 80f, 40f, p)     // Bottom-Right = YELLOW
        return bmp
    }

    /** 将正向图施加 EXIF 方向的逆变换，模拟相机原始写入像素 */
    private fun inverseOrientationBitmap(upright: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_NORMAL -> return upright.copy(Bitmap.Config.ARGB_8888, false)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                // transpose is its own inverse
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                // transverse is its own inverse
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(90f)
        }
        return Bitmap.createBitmap(upright, 0, 0, upright.width, upright.height, m, false)
    }

    private fun assertColorClose(expected: Int, actual: Int, label: String) {
        val dr = kotlin.math.abs(Color.red(expected) - Color.red(actual))
        val dg = kotlin.math.abs(Color.green(expected) - Color.green(actual))
        val db = kotlin.math.abs(Color.blue(expected) - Color.blue(actual))
        assertTrue(
            "$label expected RGB(${Color.red(expected)},${Color.green(expected)},${Color.blue(expected)}) " +
                "but got RGB(${Color.red(actual)},${Color.green(actual)},${Color.blue(actual)})",
            dr <= 40 && dg <= 40 && db <= 40
        )
    }

    @Test
    fun exifOrientations1Through8AreCorrectedAndGpsMetadataIsStripped() {
        val upright = makeUprightQuadrantBitmap()
        val orientations = listOf(
            ExifInterface.ORIENTATION_NORMAL,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270
        )

        for (o in orientations) {
            val raw = inverseOrientationBitmap(upright, o)
            val file = File(tempFolder.root, "exif_test_$o.jpg")
            FileOutputStream(file).use { out ->
                raw.compress(Bitmap.CompressFormat.JPEG, 100, out)
            }
            raw.recycle()

            val exifIn = ExifInterface(file.absolutePath)
            exifIn.setAttribute(ExifInterface.TAG_ORIENTATION, o.toString())
            exifIn.setLatLong(39.9042, 116.4074)
            exifIn.saveAttributes()

            val compressed = GymStore.compressFileToJpeg(file, maxEdge = 1280, quality = 95)
            assertNotNull("Orientation $o should compress cleanly", compressed)

            val decoded = BitmapFactory.decodeByteArray(compressed!!, 0, compressed.size)
            assertNotNull("Orientation $o should decode", decoded)
            assertEquals("Orientation $o width", 80, decoded.width)
            assertEquals("Orientation $o height", 40, decoded.height)

            assertColorClose(Color.RED, decoded.getPixel(20, 10), "Orientation $o TL")
            assertColorClose(Color.GREEN, decoded.getPixel(60, 10), "Orientation $o TR")
            assertColorClose(Color.BLUE, decoded.getPixel(20, 30), "Orientation $o BL")
            assertColorClose(Color.YELLOW, decoded.getPixel(60, 30), "Orientation $o BR")
            decoded.recycle()

            val exifOut = ExifInterface(ByteArrayInputStream(compressed))
            assertNull("Orientation $o must strip GPS latLong", exifOut.latLong)
            assertNull("Orientation $o must strip GPS latitude tag", exifOut.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull("Orientation $o must strip GPS longitude tag", exifOut.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        }
        upright.recycle()
    }

    @Test
    fun editingExistingWorkoutPersistsOnStopWithoutDuplicateOrDraftPollution() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.get(app)
        val dao = db.dao()
        dao.clearWorkouts()
        val draftStore = EntryDraftStore.create(app)
        draftStore.clear()

        val original = Workout(
            id = "wk-existing-onstop",
            date = "2026-12-10",
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(name = "卧推", sets = listOf(SetRow(w = "80", r = "10", done = true)))
            ),
            note = "初始备注"
        )
        dao.upsertWorkout(original.toEntity())

        val vm = XTrainingViewModel(app)
        vm.openExistingWorkoutSheet(original)
        vm.updateDraft { w ->
            w.copy(
                note = "切后台前改过的备注",
                exercises = listOf(
                    w.exercises[0].copy(
                        sets = w.exercises[0].sets + SetRow(w = "85", r = "8", done = true)
                    )
                )
            )
        }

        // 模拟 App 切后台（MainActivity.onStop）
        vm.flushDraftImmediately()

        // 1. 不得污染新训练草稿位
        assertFalse(draftStore.hasDraft())

        // 2. 重新读取数据库，原记录改动已保存且没有多出一条
        val all = dao.getAllWorkouts().mapNotNull { it.toModel() }
        assertEquals(1, all.size)
        assertEquals("wk-existing-onstop", all[0].id)
        assertEquals("切后台前改过的备注", all[0].note)
        assertEquals(2, all[0].exercises[0].sets.size)
        assertEquals("85", all[0].exercises[0].sets[1].w)
    }
}
