/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 37: the update check's parsing, version compare, ABI choice and session cache. */
@RunWith(AndroidJUnit4::class)
class SideravenUpdatesTest {
    @Before
    fun reset() {
        SideravenUpdateRepository.reset()
    }

    @Test
    fun `THEN a newer release is available with its notes and APK`() {
        val result = parseLatestRelease(releaseJson(), "1.3.0", listOf("arm64-v8a"))

        val update = (result as UpdateCheck.Available).update
        assertEquals("1.3.1", update.version)
        assertEquals("Notes for 1.3.1", update.notes)
        assertEquals("https://example.test/arm64.apk", update.apkUrl)
        assertEquals("https://github.com/Dweep4269/sideraven/releases/tag/v1.3.1", update.releaseUrl)
    }

    @Test
    fun `GIVEN the same or an older release THEN the check is up to date`() {
        assertEquals(UpdateCheck.UpToDate, parseLatestRelease(releaseJson(tag = "v1.3.0"), "1.3.0"))
        assertEquals(UpdateCheck.UpToDate, parseLatestRelease(releaseJson(tag = "v1.2.0"), "1.3.0"))
    }

    @Test
    fun `THEN the version compare is semantic and pre-release aware`() {
        assertEquals(0, compareVersions("1.3.0", "1.3.0"))
        assertEquals(0, compareVersions("v1.3", "1.3.0"))
        assertTrue(compareVersions("1.10.0", "1.9.9") > 0)
        assertTrue(compareVersions("1.3.1", "1.3.0") > 0)
        assertTrue(compareVersions("1.4.0-beta.1", "1.3.0") > 0)
        assertTrue(compareVersions("1.3.0-beta.1", "1.3.0") < 0)
        assertTrue(compareVersions("1.3.0-beta.2", "1.3.0-beta.1") > 0)
        assertTrue(compareVersions("1.3.0-beta", "1.3.0-beta.1") < 0)
    }

    @Test
    fun `THEN the APK follows the device ABI and falls back to any APK`() {
        val assets =
            listOf(
                "sideraven-1.3.1-arm64-v8a.apk" to "https://example.test/arm64.apk",
                "sideraven-1.3.1-x86_64.apk" to "https://example.test/x86.apk",
                "SHA256SUMS" to "https://example.test/SHA256SUMS",
            )

        assertEquals("https://example.test/x86.apk", selectApkUrl(assets, listOf("x86_64", "arm64-v8a")))
        assertEquals("https://example.test/arm64.apk", selectApkUrl(assets, listOf("armeabi-v7a")))
        assertEquals("https://example.test/arm64.apk", selectApkUrl(assets, emptyList()))
        assertNull(selectApkUrl(emptyList(), listOf("arm64-v8a")))
    }

    @Test
    fun `GIVEN no APK asset THEN the update still offers its release page`() {
        val result =
            parseLatestRelease(
                releaseJson(assets = """[{"name":"SHA256SUMS","browser_download_url":"https://example.test/SHA256SUMS"}]"""),
                "1.3.0",
                listOf("arm64-v8a"),
            )

        val update = (result as UpdateCheck.Available).update
        assertNull(update.apkUrl)
        assertEquals("https://github.com/Dweep4269/sideraven/releases/tag/v1.3.1", update.releaseUrl)
    }

    @Test
    fun `GIVEN malformed JSON or no tag THEN the check fails quietly`() {
        assertEquals(UpdateCheck.Failed, parseLatestRelease("not json", "1.3.0"))
        assertEquals(UpdateCheck.Failed, parseLatestRelease("""{"body":"no tag"}""", "1.3.0"))
    }

    @Test
    fun `GIVEN a release without a body THEN the update keeps an empty notes block`() {
        val result = parseLatestRelease("""{"tag_name":"v1.3.1"}""", "1.3.0")

        val update = (result as UpdateCheck.Available).update
        assertEquals("", update.notes)
        assertEquals("", update.releaseUrl)
    }

    @Test
    fun `WHEN a check succeeds THEN the session reuses it until forced`() =
        runBlocking {
            var calls = 0
            val fetch: suspend (String) -> String = {
                calls += 1
                releaseJson()
            }

            val first = SideravenUpdateRepository.check(currentVersion = "1.3.0", force = true, fetch = fetch)
            val second = SideravenUpdateRepository.check(currentVersion = "1.3.0", fetch = fetch)

            assertTrue(first is UpdateCheck.Available)
            assertEquals(first, second)
            assertEquals(1, calls)
        }

    @Test
    fun `WHEN the fetch fails THEN the check reports failure and never throws`() =
        runBlocking {
            val result =
                SideravenUpdateRepository.check(force = true) {
                    error("offline")
                }

            assertEquals(UpdateCheck.Failed, result)
            assertEquals(UpdateCheck.Failed, SideravenUpdateRepository.cached())
        }

    private fun releaseJson(
        tag: String = "v1.3.1",
        body: String = "Notes for 1.3.1",
        assets: String =
            """[
                {"name":"sideraven-1.3.1-arm64-v8a.apk","browser_download_url":"https://example.test/arm64.apk"},
                {"name":"SHA256SUMS","browser_download_url":"https://example.test/SHA256SUMS"}
            ]""",
    ): String =
        """{
            "tag_name":"$tag",
            "body":"$body",
            "html_url":"https://github.com/Dweep4269/sideraven/releases/tag/$tag",
            "assets":$assets
        }"""
}
