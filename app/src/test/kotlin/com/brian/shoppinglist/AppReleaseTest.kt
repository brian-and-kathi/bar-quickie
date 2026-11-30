package com.brian.shoppinglist

import com.brian.shoppinglist.util.APP_PACKAGE
import com.brian.shoppinglist.util.MILLIS_PER_DAY
import com.brian.shoppinglist.util.isInstallableUpgrade
import com.brian.shoppinglist.util.isNewerRelease
import com.brian.shoppinglist.util.isReleaseCheckDue
import com.brian.shoppinglist.util.parseLatestRelease
import com.brian.shoppinglist.util.releaseOffer
import com.brian.shoppinglist.util.shouldPromptForUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    @Test
    fun theSameVersionIsNotNewer() {
        assertFalse(isNewerRelease("1.0.0", "1.0.0"))
        assertFalse(isNewerRelease("v1.0.0", "1.0.0"))
        assertFalse(isNewerRelease("1.0.0", "v1.0.0"))
    }

    @Test
    fun aHigherDottedNumberIsNewer() {
        assertTrue(isNewerRelease("1.0.0", "1.0.1"))
        assertTrue(isNewerRelease("1.0.0", "v1.0.1"))
        assertTrue(isNewerRelease("1.0.9", "1.0.10"))
        assertFalse(isNewerRelease("1.0.1", "1.0.0"))
        assertFalse(isNewerRelease("1.0.0", "latest"))
    }

    @Test
    fun aReleaseCheckIsDueADayAfterTheLastOne() {
        assertFalse(isReleaseCheckDue(1_000L, 1_000L + MILLIS_PER_DAY - 1))
        assertTrue(isReleaseCheckDue(1_000L, 1_000L + MILLIS_PER_DAY))
        assertTrue(isReleaseCheckDue(0L, MILLIS_PER_DAY))
    }

    @Test
    fun laterAndAnExistingPromptSuppressThatVersion() {
        assertTrue(shouldPromptForUpdate("1.0.1", dismissedVersion = null, promptedVersion = null))
        assertFalse(shouldPromptForUpdate("1.0.1", dismissedVersion = "1.0.1", promptedVersion = null))
        assertFalse(shouldPromptForUpdate("1.0.1", dismissedVersion = null, promptedVersion = "1.0.1"))
        assertTrue(shouldPromptForUpdate("1.0.2", dismissedVersion = "1.0.1", promptedVersion = "1.0.1"))
    }

    @Test
    fun parsesTheLatestReleaseTagAndHttpsApk() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://github.com/notes.txt"},
                {"name": "shopping-list-1.0.1.apk", "browser_download_url": "https://github.com/shopping-list.apk"}
              ]
            }
        """.trimIndent()
        val release = parseLatestRelease(json)
        assertEquals("v1.0.1", release?.version)
        assertEquals("https://github.com/shopping-list.apk", release?.downloadUrl)
        val offer = releaseOffer(release!!.version, release.downloadUrl, "1.0.0")
        assertEquals("1.0.1", offer?.versionName)
        assertEquals("https://github.com/shopping-list.apk", offer?.apkUrl)
        assertNull(releaseOffer("1.0.0", "https://github.com/shopping-list.apk", "1.0.0"))
    }

    @Test
    fun prefersTheApkWhoseNameContainsTheVersion() {
        val json = """
            {"tag_name":"v1.0.1","assets":[
              {"name":"other.apk","browser_download_url":"https://github.com/other.apk"},
              {"name":"shopping-list-1.0.1.apk","browser_download_url":"https://github.com/shopping-list.apk"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://github.com/shopping-list.apk",
            parseLatestRelease(json)?.downloadUrl
        )
        val ambiguous = """
            {"tag_name":"v1.0.1","assets":[
              {"name":"a.apk","browser_download_url":"https://github.com/a.apk"},
              {"name":"b.apk","browser_download_url":"https://github.com/b.apk"}
            ]}
        """.trimIndent()
        assertNull(parseLatestRelease(ambiguous)?.downloadUrl)
        val insecure = """
            {"tag_name":"v1.0.1","assets":[
              {"name":"shopping-list-1.0.1.apk","browser_download_url":"http://github.com/shopping-list.apk"}
            ]}
        """.trimIndent()
        assertNull(parseLatestRelease(insecure)?.downloadUrl)
    }

    @Test
    fun rejectsAnApkFromAnotherPackage() {
        assertTrue(isInstallableUpgrade(APP_PACKAGE, 2L, 1L))
        assertFalse(isInstallableUpgrade(APP_PACKAGE, 1L, 1L))
        assertFalse(isInstallableUpgrade("com.example.other", 9L, 1L))
        assertFalse(isInstallableUpgrade(null, 9L, 1L))
    }
}
