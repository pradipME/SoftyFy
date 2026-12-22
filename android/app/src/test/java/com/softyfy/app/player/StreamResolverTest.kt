package com.softyfy.app.player

import com.softyfy.app.data.repository.StreamVariants
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
