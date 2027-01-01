package com.softyfy.app.player

import com.softyfy.app.data.repository.StreamVariants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class StreamResolverTest {

    @Test
    fun stream_fetch_retries_once_after_failure() {
        var attempts = 0
        val resolver = StreamResolver(
            fetch = {
                attempts++
                if (attempts == 1) throw IllegalStateException("HTTP 403") else StreamVariants("high", "low")
            },
        )

        assertEquals("high", resolver.resolvedUrl("video-1"))
        assertEquals(2, attempts)
    }

    @Test
    fun cached_stream_url_avoids_second_fetch() {
        var attempts = 0
        val resolver = StreamResolver(
            fetch = {
                attempts++
                StreamVariants("high", "low")
            },
        )

        resolver.resolvedUrl("video-1")
        resolver.resolvedUrl("video-1")

        assertEquals(1, attempts)
    }

    @Test
    fun mobile_data_uses_low_variant() {
        val resolver = StreamResolver(
            fetch = { StreamVariants("high", "low") },
            preferLowProvider = { true },
        )

        assertEquals("low", resolver.resolvedUrl("video-1"))
    }

    @Test
    fun concurrent_resolutions_share_one_backend_call() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        var attempts = 0
        val resolver = StreamResolver(
            fetch = {
                attempts++
                started.countDown()
                assertTrue(release.await(5, TimeUnit.SECONDS))
                StreamVariants("high", "low")
            },
        )

        val first = Thread { assertEquals("high", resolver.resolvedUrl("video-1")) }
        val second = Thread { assertEquals("high", resolver.resolvedUrl("video-1")) }
        first.start()
        assertTrue(started.await(5, TimeUnit.SECONDS))
        assertTrue(resolver.isResolving("video-1"))
        second.start()
        Thread.sleep(50)
        release.countDown()
        first.join(5_000)
        second.join(5_000)

        assertEquals(1, attempts)
        assertFalse(resolver.isResolving("video-1"))
    }
}
