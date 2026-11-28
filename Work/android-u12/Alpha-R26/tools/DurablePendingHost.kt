package de.dartvision.neo.recovery

import java.io.*
import java.nio.channels.FileChannel
import java.nio.file.*
import java.security.MessageDigest
import java.util.UUID

/** Host-only reconstruction of J01. Not an Android journal or automatic scoring path. */
internal data class PendingRequest(val eventId: String, val session: String, val before: Long,
                                   val payload: String, val evidenceSha256: String) {
    init {
        require(UUID.fromString(eventId).toString() == eventId)
        require(session.matches(Regex("[A-Za-z0-9_-]{1,64}")) && before >= 0)
        require(payload.toByteArray(Charsets.UTF_8).size in 1..MAX_PAYLOAD)
        require(evidenceSha256.matches(Regex("[a-f0-9]{64}")))
    }
    companion object { const val MAX_PAYLOAD = 1024 * 1024 }
}
internal enum class ReceiptStatus { COMMITTED, ABSENT, CONFLICT, UNKNOWN }
internal data class Receipt(val status: ReceiptStatus, val request: PendingRequest? = null, val revision: Long? = null)

internal object PendingCodec {
    private val magic = "DVJ01-HOST-1\n".toByteArray(Charsets.US_ASCII)
    private fun hash(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)
    private fun DataOutputStream.text(s: String) {
        val b = s.toByteArray(Charsets.UTF_8); writeInt(b.size); write(b)
    }
    private fun DataInputStream.text(max: Int): String {
        val n = readInt(); require(n in 1..max)
        val bytes = ByteArray(n); readFully(bytes)
        val s = bytes.toString(Charsets.UTF_8); require(s.toByteArray(Charsets.UTF_8).contentEquals(bytes))
        return s
    }
    fun encode(r: PendingRequest): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { it.write(magic); it.text(r.eventId); it.text(r.session); it.writeLong(r.before); it.text(r.payload); it.text(r.evidenceSha256) }
        val data = bytes.toByteArray(); return data + hash(data)
    }
    fun decode(b: ByteArray): PendingRequest {
        require(b.size in (magic.size + 32)..(PendingRequest.MAX_PAYLOAD + 512))
        val data = b.copyOfRange(0,b.size-32)
        require(MessageDigest.isEqual(hash(data),b.copyOfRange(b.size-32,b.size))) { "Pending checksum mismatch" }
        return DataInputStream(ByteArrayInputStream(data)).use {
            val tag = ByteArray(magic.size); it.readFully(tag); require(tag.contentEquals(magic))
            val r = PendingRequest(it.text(36),it.text(64),it.readLong(),it.text(PendingRequest.MAX_PAYLOAD),it.text(64))
            require(it.read() == -1); r
        }
    }
}

internal enum class PendingWritePoint { BEFORE_WRITE, TEMP_FORCED, RENAMED }

/** One outstanding request per isolated host directory; retained after resolution for audit.
 * No resend or delete method. Reconciliation is read-only. Atomic move must be supported. */
internal class DurablePendingHost(
    private val root: Path,
    private val onWritePoint: (PendingWritePoint) -> Unit = {},
) {
    private val pending = root.resolve("pending.bin")
    private val lock = root.resolve("pending.lock")
    init { require(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) && root.toRealPath() == root.toAbsolutePath().normalize()) }
    private fun <T> locked(f: () -> T): T {
        FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS).use { channel ->
            val lease = channel.tryLock() ?: error("Coordinator already running")
            lease.use { return f() }
        }
    }
    private fun persist(r: PendingRequest) {
        check(!Files.exists(pending,LinkOption.NOFOLLOW_LINKS)) { "Pending already exists: reconcile only" }
        val temp = Files.createTempFile(root,".pending-",".tmp")
        try {
            onWritePoint(PendingWritePoint.BEFORE_WRITE)
            FileChannel.open(temp,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS).use { ch ->
                val b = java.nio.ByteBuffer.wrap(PendingCodec.encode(r)); while (b.hasRemaining()) ch.write(b); ch.force(true)
            }
            onWritePoint(PendingWritePoint.TEMP_FORCED)
            Files.move(temp,pending,StandardCopyOption.ATOMIC_MOVE)
            onWritePoint(PendingWritePoint.RENAMED)
            // Linux host: fail closed if directory fsync is unavailable. Never send before it.
            FileChannel.open(root,StandardOpenOption.READ).use { it.force(true) }
        } finally { Files.deleteIfExists(temp) }
    }
    private fun read(): PendingRequest {
        check(Files.isRegularFile(pending,LinkOption.NOFOLLOW_LINKS))
        FileChannel.open(pending,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS).use { ch ->
            val n = ch.size(); require(n in 1..(PendingRequest.MAX_PAYLOAD+512).toLong())
            val b = java.nio.ByteBuffer.allocate(n.toInt()); while (b.hasRemaining()) check(ch.read(b) > 0)
            check(ch.size() == n); return PendingCodec.decode(b.array())
        }
    }
    private fun classify(r: PendingRequest, result: Receipt): Receipt = when(result.status) {
        ReceiptStatus.COMMITTED -> if (result.request == r && r.before < Long.MAX_VALUE &&
            result.revision == r.before + 1) result else Receipt(ReceiptStatus.CONFLICT)
        ReceiptStatus.ABSENT -> if(result.request == null && result.revision == null) result else Receipt(ReceiptStatus.UNKNOWN)
        ReceiptStatus.CONFLICT -> Receipt(ReceiptStatus.CONFLICT)
        ReceiptStatus.UNKNOWN -> Receipt(ReceiptStatus.UNKNOWN)
    }
    fun submit(r: PendingRequest, transport: (PendingRequest) -> Receipt): Receipt = locked {
        persist(r) // On any failure, do not call transport.
        try { classify(r,transport(r)) } catch (_: Exception) { Receipt(ReceiptStatus.UNKNOWN) }
    }
    fun reconcile(query: (PendingRequest) -> Receipt): Receipt = locked {
        try { val r = read(); classify(r,query(r)) } catch (_: Exception) { Receipt(ReceiptStatus.UNKNOWN) }
    }
}
