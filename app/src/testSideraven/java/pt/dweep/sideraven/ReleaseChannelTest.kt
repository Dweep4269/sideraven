/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.fenix.ReleaseChannel
import org.mozilla.fenix.releaseChannelForBuildType

class ReleaseChannelTest {
    @Test
    fun `WHEN the build type is forkDebugMinified THEN it is the ForkDebug dev channel`() {
        val channel = releaseChannelForBuildType("forkDebugMinified")

        assertEquals(ReleaseChannel.ForkDebug, channel)
        assertTrue(channel.isDebug)
        assertFalse(channel.isReleased)
        assertTrue(channel.isFork)
    }

    @Test
    fun `all build types map to their channels`() {
        assertEquals(ReleaseChannel.Debug, releaseChannelForBuildType("debug"))
        assertEquals(ReleaseChannel.Nightly, releaseChannelForBuildType("nightly"))
        assertEquals(ReleaseChannel.Nightly, releaseChannelForBuildType("benchmark"))
        assertEquals(ReleaseChannel.Beta, releaseChannelForBuildType("beta"))
        assertEquals(ReleaseChannel.Release, releaseChannelForBuildType("release"))
        assertEquals(ReleaseChannel.ForkDebug, releaseChannelForBuildType("forkDebug"))
        assertEquals(ReleaseChannel.ForkRelease, releaseChannelForBuildType("forkRelease"))
    }

    @Test
    fun `WHEN the build type is unknown THEN it throws`() {
        assertThrows(IllegalStateException::class.java) { releaseChannelForBuildType("other") }
    }
}
