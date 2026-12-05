package de.uni.youtubeaa.car

import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteredLoadControlTest {

    @Test fun `forwards mandatory player-specific load control methods`() {
        val delegate = DefaultLoadControl.Builder()
            .setBackBuffer(2_000, true)
            .build()
        val loadControl = PlayerFactory.MeteredLoadControl(delegate, isMetered = { false })
        val playerId = PlayerId.UNSET

        // Media3 calls these while constructing ExoPlayer. LoadControl's compatibility defaults
        // throw IllegalStateException, which is the regression this adapter must never expose.
        assertEquals(delegate.getBackBufferDurationUs(playerId), loadControl.getBackBufferDurationUs(playerId))
        assertEquals(delegate.retainBackBufferFromKeyframe(playerId), loadControl.retainBackBufferFromKeyframe(playerId))
        assertNotNull(loadControl.getAllocator(playerId))

        // The remaining player lifecycle defaults throw for the same reason if they are not
        // forwarded explicitly. A complete start/stop/release cycle must remain safe.
        loadControl.onPrepared(playerId)
        loadControl.onStopped(playerId)
        loadControl.onReleased(playerId)
    }

    @Test fun `metered loading pauses at the ceiling and resumes below the minimum buffer`() {
        var metered = true
        val loadControl = PlayerFactory.MeteredLoadControl(DefaultLoadControl(), isMetered = { metered })
        fun load(bufferedMs: Long) = loadControl.decide(delegateWants = true, bufferedDurationUs = bufferedMs * 1_000L)

        assertTrue(load(5_000))
        assertTrue(load(14_000))
        assertFalse(load(15_000))
        // Played down from the ceiling: still paused until the regular minimum (8 s).
        assertFalse(load(12_000))
        assertFalse(load(8_500))
        assertTrue(load(7_900))
        assertTrue(load(12_000))
        // Wi-Fi again: the regular 30 s read-ahead applies at once.
        assertFalse(load(15_000))
        metered = false
        assertTrue(load(20_000))
        // DefaultLoadControl's own "no" always wins.
        assertFalse(loadControl.decide(delegateWants = false, bufferedDurationUs = 1_000L))
    }
}
