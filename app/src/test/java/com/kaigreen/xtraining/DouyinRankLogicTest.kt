package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import org.junit.Assert.*
import org.junit.Test

class DouyinRankLogicTest {

    @Test
    fun formatCountMatchesChineseVideoConventions() {
        assertEquals("0", DouyinRankLogic.formatCount(0))
        assertEquals("999", DouyinRankLogic.formatCount(999))
        assertEquals("9999", DouyinRankLogic.formatCount(9999))
        assertEquals("1万", DouyinRankLogic.formatCount(10_000))
        assertEquals("1.2万", DouyinRankLogic.formatCount(12_400))
        assertEquals("12.6万", DouyinRankLogic.formatCount(126_000))
        assertEquals("1亿", DouyinRankLogic.formatCount(100_000_000))
        assertEquals("1.2亿", DouyinRankLogic.formatCount(120_000_000))
    }

    @Test
    fun rankingByHotLikesCollectsAndCategoryFilter() {
        val boardWeekly = DouyinBoardConfig(id = "weekly", title = "周榜", includeAll = false)
        val boardAll = DouyinBoardConfig(id = "all", title = "总榜", includeAll = true)

        val items = listOf(
            DouyinVideo(id = "a", title = "A", creator = "C1", category = "动作教学", boards = listOf("weekly", "all"), hot = 300, likes = 100, collects = 500),
            DouyinVideo(id = "b", title = "B", creator = "C2", category = "动作教学", boards = listOf("weekly"), hot = 150, likes = 800, collects = 200),
            DouyinVideo(id = "c", title = "C", creator = "C3", category = "饮食减脂", boards = listOf("all"), hot = 999, likes = 999, collects = 999)
        )

        val weeklyHot = DouyinRankLogic.ranked(items, boardWeekly, DouyinSort.HOT)
        assertEquals(listOf("a", "b"), weeklyHot.map { it.id })

        val weeklyLikes = DouyinRankLogic.ranked(items, boardWeekly, DouyinSort.LIKES)
        assertEquals(listOf("b", "a"), weeklyLikes.map { it.id })

        val weeklyCollects = DouyinRankLogic.ranked(items, boardWeekly, DouyinSort.COLLECTS)
        assertEquals(listOf("a", "b"), weeklyCollects.map { it.id })

        val allFiltered = DouyinRankLogic.ranked(items, boardAll, DouyinSort.HOT, category = "饮食减脂")
        assertEquals(listOf("c"), allFiltered.map { it.id })

        val cats = DouyinRankLogic.categories(items, boardAll)
        assertEquals(listOf("动作教学", "饮食减脂"), cats)
    }

    @Test
    fun defaultOfflineFallbackJsonParsesCleanly() {
        val payload = UiState.defaultDouyinRankPayload()
        assertTrue(payload.items.size >= 10)
        val boards = DouyinRankLogic.resolvedBoards(payload)
        assertTrue(boards.size >= 2)
        val firstRanked = DouyinRankLogic.ranked(payload.items, boards.first(), DouyinSort.HOT)
        assertTrue(firstRanked.isNotEmpty())
    }
}
