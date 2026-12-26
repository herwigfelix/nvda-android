package org.talkingeye.nvda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdaterTest {

    private fun release(version: String, prerelease: Boolean = false) = AppRelease(version, prerelease, "", 0, "")

    @Test
    fun versionsAreOrderedAsNvdaNumbersThem() {
        val sorted = listOf("0.9", "1.0alpha2", "1.0beta1", "1.0beta2", "1.0beta10", "1.0rc1", "1.0", "1.0.1", "1.1beta1", "1.10")
        assertEquals(sorted, sorted.shuffled().sortedBy { AppVersion.parse(it)!! })
        assertEquals(0, AppVersion.parse("v1.0")!!.compareTo(AppVersion.parse("1.0.0")!!))
        for (text in listOf("", "nightly", "1.0-beta1", "1.0beta", "../1.0")) assertNull(AppVersion.parse(text))
    }

    @Test
    fun testVersionsAreOfferedOnlyToTestVersions() {
        val releases = listOf(release("1.0"), release("1.1beta1", true), release("nightly", true), release("0.9"))
        assertEquals("1.1beta1", AppRelease.newest(releases, "1.0beta1")?.version)
        assertNull(AppRelease.newest(releases, "1.0"))
        assertEquals("1.0", AppRelease.newest(releases, "0.9")?.version)
        assertNull(AppRelease.newest(releases, "1.1beta1"))
        assertNull(AppRelease.newest(listOf(release("1.1", prerelease = true)), "1.0"))
    }
}
