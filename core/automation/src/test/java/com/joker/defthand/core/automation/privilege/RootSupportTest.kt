package com.joker.defthand.core.automation.privilege

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 直接 Root 入口探测的文件访问边界。 */
class RootSupportTest {
    /** 独立命令搜索目录。 */
    @get:Rule
    val folder = TemporaryFolder()

    /** 不接受空路径、相对目录、同名目录或不可执行文件。 */
    @Test
    fun ignoresInvalidCandidates() {
        val directory = folder.newFolder("bin")
        val su = File(directory, "su")
        assertTrue(su.mkdir())
        assertFalse(RootSupport.hasExecutableSu(directory.absolutePath))
        assertTrue(su.delete())
        assertTrue(su.createNewFile())
        assertFalse(RootSupport.hasExecutableSu(directory.absolutePath))
        assertFalse(RootSupport.hasExecutableSu(":.:bin"))
    }

    /** 检测命令文件时不运行脚本。 */
    @Test
    fun detectsWithoutExecuting() {
        val marker = File(folder.root, "executed")
        val su = folder.newFile("su")
        su.writeText("#!/bin/sh\ntouch '${marker.absolutePath}'\n")
        assertTrue(su.setExecutable(true))
        assertTrue(RootSupport.hasExecutableSu("/missing:${folder.root.absolutePath}"))
        assertFalse(marker.exists())
    }
}
