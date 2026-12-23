package com.kaigreen.xtraining
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.ui.theme.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SwipeCancelTest {
    @get:Rule val c = createComposeRule()
    private fun run(end: TouchInjectionScope.() -> Unit): Int {
        var n = 0
        c.setContent { SwipeToDeleteRow("a", rememberSwipeGroupState(), onDelete = { n++ }) { Text("x", Modifier.fillMaxWidth().height(60.dp).testTag("row")) } }
        c.onNodeWithTag("row").performTouchInput { down(centerRight.copy(x = width - 5f)); repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(-width * 0.035f, 0f)) }; end() }
        c.waitForIdle(); return n
    }
    @Test fun up_past55_deletes() = assertEquals(1, run { up() })
    @Test fun systemCancel_past55_mustNotDelete() = assertEquals(0, run { cancel() })
}
