package com.kaigreen.xtraining.data

/**
 * 1.3 功能开关：赛事和热门两页从底栏拿掉，代码和用户关注过的赛事数据全部保留，
 * 关掉后不再在后台请求它们的数据。
 */
object FeatureFlags {
    const val racesTab: Boolean = false
    const val hotTab: Boolean = false
}
