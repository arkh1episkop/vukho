package app.vukho.audio

/** Splits a PCM byte stream into fixed even-sized frames, keeping the tail for the next push. */
class PcmChunker(private val chunkBytes: Int) {
    init {
        require(chunkBytes > 0 && chunkBytes % 2 == 0) { "chunk must be a positive even size" }
    }

    private var buffer = ByteArray(0)

    fun push(data: ByteArray): List<ByteArray> {
        if (data.isEmpty()) return emptyList()
        val merged = ByteArray(buffer.size + data.size)
        System.arraycopy(buffer, 0, merged, 0, buffer.size)
        System.arraycopy(data, 0, merged, buffer.size, data.size)
        val count = merged.size / chunkBytes
        if (count == 0) {
            buffer = merged
            return emptyList()
        }
        val out = ArrayList<ByteArray>(count)
        var offset = 0
        repeat(count) {
            out.add(merged.copyOfRange(offset, offset + chunkBytes))
            offset += chunkBytes
        }
        buffer = if (offset == merged.size) ByteArray(0) else merged.copyOfRange(offset, merged.size)
        return out
    }

    fun pendingBytes(): Int = buffer.size

    fun clear() {
        buffer = ByteArray(0)
    }
}
