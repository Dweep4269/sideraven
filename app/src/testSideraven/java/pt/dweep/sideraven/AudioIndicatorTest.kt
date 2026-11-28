/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.graphics.Bitmap
import io.mockk.mockk
import io.mockk.verify
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.MediaSessionState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.mediasession.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audio state flows from the browser store into Tab List items and the media row (ticket 31). */
class AudioIndicatorTest {
    private fun media(
        playback: MediaSession.PlaybackState,
        muted: Boolean = false,
        title: String? = null,
        artist: String? = null,
        features: Long = MediaSession.Feature.NONE,
        artwork: (suspend () -> Bitmap?)? = null,
    ) = MediaSessionState(
        controller = mockk(relaxed = true),
        metadata = title?.let { MediaSession.Metadata(title = it, artist = artist, album = null, getArtwork = artwork) },
        playbackState = playback,
        muted = muted,
        features = MediaSession.Feature(features),
    )

    private val store =
        BrowserStore().apply {
            dispatch(TabListAction.AddTabAction(createTab("https://silent.example", id = "silent"), select = true))
            dispatch(
                TabListAction.AddTabAction(
                    createTab("https://music.example", id = "music").copy(
                        mediaSessionState =
                            media(
                                MediaSession.PlaybackState.PLAYING,
                                title = "Song",
                                artist = "Artist",
                                features = MediaSession.Feature.NEXT_TRACK or MediaSession.Feature.PREVIOUS_TRACK,
                                artwork = { null },
                            ),
                    ),
                ),
            )
            dispatch(
                TabListAction.AddTabAction(
                    createTab("https://muted.example", id = "muted")
                        .copy(mediaSessionState = media(MediaSession.PlaybackState.PLAYING, muted = true)),
                ),
            )
            dispatch(
                TabListAction.AddTabAction(
                    createTab("https://paused.example", id = "paused").copy(mediaSessionState = media(MediaSession.PlaybackState.PAUSED)),
                ),
            )
        }

    private fun mediaState(state: mozilla.components.browser.state.state.BrowserState = store.state) =
        state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser).media

    @Test
    fun `THEN playing, muted and silent tabs are told apart`() {
        val audio =
            store.state
                .toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser)
                .tabs
                .associate { it.id to it.audio }

        assertEquals(TabAudio.None, audio["silent"])
        assertEquals(TabAudio.Playing, audio["music"])
        assertEquals(TabAudio.Muted, audio["muted"])
        assertEquals(TabAudio.None, audio["paused"])
    }

    @Test
    fun `WHEN the audio indicator is tapped THEN that tab is muted or unmuted`() {
        val toggled = mutableListOf<String>()
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, toggleMute = { toggled += it })

        handler.handle(
            SidebarIntent.ToggleMute("music"),
            store.state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser),
        )

        assertEquals(listOf("music"), toggled)
    }

    @Test
    fun `THEN the media row follows the playing tab, not the selected one`() {
        val media = mediaState()!!

        assertEquals("music", media.tabId)
        assertEquals("Song", media.title)
        assertEquals("Artist", media.artist)
        assertTrue(media.isPlaying)
        assertTrue(media.canNext)
        assertTrue(media.canPrevious)
    }

    @Test
    fun `THEN the media row keeps its metadata through the sidebar view`() {
        val media = mediaState(store.state.sidebarView())!!

        assertEquals("music", media.tabId)
        assertEquals("Song", media.title)
        assertTrue(media.canNext)
        assertTrue(media.canPrevious)
    }

    @Test
    fun `THEN the media row carries the album art through the sidebar view`() {
        val media = mediaState(store.state.sidebarView())!!

        assertNotNull(media.artwork)
    }

    @Test
    fun `WHEN a tab is muted from the Sidebar THEN its mark flips to muted and back`() {
        val muted =
            store.state
                .toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser, mutedTabIds = setOf("music"))
                .tabs
                .first { it.id == "music" }
                .audio
        val unmuted =
            store.state
                .toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser, mutedTabIds = emptySet())
                .tabs
                .first { it.id == "music" }
                .audio

        assertEquals(TabAudio.Muted, muted)
        assertEquals(TabAudio.Playing, unmuted)
    }

    @Test
    fun `THEN the muted set toggles both ways`() {
        assertEquals(setOf("music"), emptySet<String>().toggledMute("music", wasMuted = false))
        assertEquals(emptySet<String>(), setOf("music").toggledMute("music", wasMuted = true))
    }

    @Test
    fun `WHEN the media bar is tapped THEN its tab is selected`() {
        val selected = mutableListOf<String>()
        val handler = SidebarIntentHandler(selectTab = { selected += it }, openNewTab = {})
        val state = store.state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser)

        handler.handle(SidebarIntent.SelectTab("music"), state)

        assertEquals(listOf("music"), selected)
    }

    @Test
    fun `GIVEN only a paused session THEN the row stays and shows Play`() {
        val paused =
            BrowserStore().apply {
                dispatch(
                    TabListAction.AddTabAction(
                        createTab("https://paused.example", id = "paused").copy(mediaSessionState = media(MediaSession.PlaybackState.PAUSED, title = "Paused song")),
                    ),
                )
            }

        val media = mediaState(paused.state)!!

        assertEquals("paused", media.tabId)
        assertEquals("Paused song", media.title)
        assertFalse(media.isPlaying)
    }

    @Test
    fun `WHEN playback stops THEN the row goes away`() {
        val stopped =
            BrowserStore().apply {
                dispatch(
                    TabListAction.AddTabAction(
                        createTab("https://stopped.example", id = "stopped").copy(mediaSessionState = media(MediaSession.PlaybackState.STOPPED)),
                    ),
                )
            }

        assertNull(mediaState(stopped.state))
    }

    @Test
    fun `WHEN the media controls are tapped THEN the handler forwards the playing tab`() {
        val actions = mutableListOf<String>()
        val handler =
            SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                mediaPlayPause = { actions += "playPause:$it" },
                mediaNext = { actions += "next:$it" },
                mediaPrevious = { actions += "previous:$it" },
            )
        val state = store.state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser)

        handler.handle(SidebarIntent.MediaPlayPause("music"), state)
        handler.handle(SidebarIntent.MediaNext("music"), state)
        handler.handle(SidebarIntent.MediaPrevious("music"), state)

        assertEquals(listOf("playPause:music", "next:music", "previous:music"), actions)
    }

    @Test
    fun `WHEN play-pause is toggled THEN a playing session pauses and a paused one plays`() {
        val playing = media(MediaSession.PlaybackState.PLAYING)
        playing.togglePlayPause()
        verify { playing.controller.pause() }

        val paused = media(MediaSession.PlaybackState.PAUSED)
        paused.togglePlayPause()
        verify { paused.controller.play() }
    }

    @Test
    fun `THEN the progress fraction clamps and hides an unknown duration`() {
        assertEquals(0.5f, mediaProgress(30.0, 60.0)!!, 0.001f)
        assertEquals(1f, mediaProgress(90.0, 60.0)!!, 0.001f)
        assertEquals(0f, mediaProgress(-5.0, 60.0)!!, 0.001f)
        assertNull(mediaProgress(0.0, 0.0))
        assertNull(mediaProgress(0.0, -1.0))
    }
}
