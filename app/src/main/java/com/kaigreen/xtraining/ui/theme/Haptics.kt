package com.kaigreen.xtraining.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * 全 App 统一触感反馈（C7）：
 * API 30+ 使用 CONFIRM / REJECT，低版本自动降级 KEYBOARD_TAP / LONG_PRESS
 */
object Haptics {
    fun tap(view: View?) {
        view ?: return
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CLOCK_TICK
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            view.performHapticFeedback(code)
        }
    }

    fun success(view: View?) {
        view ?: return
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            view.performHapticFeedback(code)
        }
    }

    fun warning(view: View?) {
        view ?: return
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(code)
        }
    }
}
