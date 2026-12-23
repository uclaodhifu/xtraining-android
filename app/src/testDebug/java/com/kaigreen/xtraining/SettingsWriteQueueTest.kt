package com.kaigreen.xtraining

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * 设置写入排队时不能依赖主线程：主线程上发起的写入还没轮到主线程处理，后面的写入也要能完成。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SettingsWriteQueueTest {
    @Test
    fun laterWrite_completes_evenIfMainThreadNeverRunsAgain() {
        val store = SettingsStore(ApplicationProvider.getApplicationContext<Application>())
        CoroutineScope(Dispatchers.Main).launch { store.setTimedMap(mapOf("平板支撑" to true)) }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(300)
        // 这里故意不再处理主线程消息
        val done = runBlocking { withTimeoutOrNull(10_000) { store.setTimedMap(emptyMap()) } }
        assertNotNull("后面的设置写入被前一次卡住", done)
    }
}
