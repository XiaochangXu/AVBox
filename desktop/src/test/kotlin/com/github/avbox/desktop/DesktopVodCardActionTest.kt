package com.github.avbox.desktop

import com.github.avbox.osc.bean.Movie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopVodCardActionTest {

    private fun video(
        id: String? = "1001",
        name: String? = "片名",
        tag: String? = null,
        action: String? = null,
        sourceKey: String? = "demo",
    ): Movie.Video = Movie.Video().apply {
        this.id = id
        this.name = name
        this.tag = tag
        this.action = action
        this.sourceKey = sourceKey
    }

    private val normalSource: (String) -> Boolean = { false }

    private val indexSource: (String) -> Boolean = { true }

    @Test
    fun actionWinsOverEverythingElse() {
        val target = resolveDesktopCardTarget(
            video(tag = "folder", action = "{\"do\":\"x\"}", id = "msearch:1"),
            indexSource,
        )
        assertTrue(target is DesktopCardTarget.Action)
    }

    @Test
    fun folderTagRoutesToFolderEvenForIndexSource() {
        val target = resolveDesktopCardTarget(video(tag = "folder", id = "msearch:folder"), indexSource)
        assertTrue(target is DesktopCardTarget.Folder)
    }

    @Test
    fun normalIdOnNormalSourceOpensDetail() {
        val target = resolveDesktopCardTarget(video(id = "1001"), normalSource)
        assertTrue(target is DesktopCardTarget.Detail)
        assertEquals("1001", (target as DesktopCardTarget.Detail).video.id)
    }

    @Test
    fun indexSourceFallsBackToSearch() {
        val target = resolveDesktopCardTarget(video(id = "1001"), indexSource)
        assertTrue(target is DesktopCardTarget.Search)
        assertEquals("片名", (target as DesktopCardTarget.Search).title)
    }

    @Test
    fun searchPrefixedIdFallsBackToSearch() {
        val target = resolveDesktopCardTarget(video(id = "msearch:abc"), normalSource)
        assertTrue(target is DesktopCardTarget.Search)
    }

    @Test
    fun missingIdFallsBackToSearch() {
        val target = resolveDesktopCardTarget(video(id = ""), normalSource)
        assertTrue(target is DesktopCardTarget.Search)
    }

    @Test
    fun missingSourceFallsBackToSearch() {
        val target = resolveDesktopCardTarget(video(sourceKey = null), normalSource)
        assertTrue(target is DesktopCardTarget.Search)
    }

    @Test
    fun legacyBasesetItemUsesIdAsAction() {
        val target = resolveDesktopCardTarget(video(id = "config-center", sourceKey = "baseset"), normalSource)
        assertTrue("配置中心条目必须走 action 而不是详情", target is DesktopCardTarget.Action)
        assertEquals("config-center", (target as DesktopCardTarget.Action).action)
    }

    @Test
    fun blankActionDoesNotOverrideFolder() {
        val target = resolveDesktopCardTarget(video(tag = "folder", action = ""), normalSource)
        assertTrue(target is DesktopCardTarget.Folder)
    }
}
