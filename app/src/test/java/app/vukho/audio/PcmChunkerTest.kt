package app.vukho.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmChunkerTest {
    @Test
    fun splitsAndKeepsRemainder() {
        val chunker = PcmChunker(4)
        assertEquals(0, chunker.push(ByteArray(0)).size)
        val first = chunker.push(byteArrayOf(1, 2, 3, 4, 5))
        assertEquals(1, first.size)
        assertEquals(listOf<Byte>(1, 2, 3, 4), first[0].toList())
        assertEquals(1, chunker.pendingBytes())
        val second = chunker.push(byteArrayOf(6, 7, 8))
        assertEquals(1, second.size)
        assertEquals(listOf<Byte>(5, 6, 7, 8), second[0].toList())
        assertEquals(0, chunker.pendingBytes())
    }

    @Test
    fun clearDropsTail() {
        val chunker = PcmChunker(4)
        chunker.push(byteArrayOf(1, 2))
        assertEquals(2, chunker.pendingBytes())
        chunker.clear()
        assertEquals(0, chunker.pendingBytes())
    }
}
