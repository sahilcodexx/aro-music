package com.aro.music.data.innertube

import com.metrolist.innertubex.extraction.ExtractedStream
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DownloadExtractionPolicyTest {
    @Test fun `download mapping keeps mandatory bounded ranges even without optional chunking`() {
        val source = ExtractedStream(
            videoId = "test", audioUrl = "https://example.com/audio", headers = emptyMap(),
            loudnessDb = null, expiresAt = null, contentLengthBytes = 2_500_000,
            itag = 140, mimeType = "audio/mp4", codecs = "mp4a.40.2", bitrate = 128_000,
            sampleRate = 44_100, clientName = "IOS", profileId = "test",
            requireBoundedRange = true, rangeChunkSizeBytes = 1_048_576, useRangeChunks = false,
        )
        for (required in listOf(false, true)) {
            for (chunked in listOf(false, true)) {
                val mapped = toInnerTubeStream("test", source.copy(requireBoundedRange = required, useRangeChunks = chunked))
                assertEquals(required || chunked, mapped.useRangeChunks)
                assertEquals(source.rangeChunkSizeBytes, mapped.rangeChunkSizeBytes)
                assertEquals(source.contentLengthBytes, mapped.contentLengthBytes)
                assertEquals(source.audioUrl, mapped.audioUrl)
            }
        }
    }

    @Test fun `downloads require standalone audio transports while playback keeps HLS`() {
        val download = extractionHints(forDownload = true)
        assertFalse(download.allowHls)
        assertTrue(download.allowSabr)
        assertFalse(download.wantVideo)
        assertTrue(extractionHints(forDownload = false).allowHls)
    }
}
