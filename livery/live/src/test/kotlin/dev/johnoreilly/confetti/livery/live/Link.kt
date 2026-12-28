package dev.johnoreilly.confetti.livery.live

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** One person's way to the server at [target]: [millis] long each way, counted, and it can break. */
class Link(private val target: Int, @Volatile var millis: Long = 0) : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val sockets = CopyOnWriteArrayList<Socket>()
    val port: Int get() = server.localPort
    val up = AtomicLong()
    val down = AtomicLong()

    @Volatile
    var broken = false
        set(value) {
            field = value
            if (value) sockets.forEach { it.close() }
        }

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val near = runCatching { server.accept() }.getOrNull() ?: break
                if (broken) {
                    near.close()
                    continue
                }
                val far = Socket(InetAddress.getLoopbackAddress(), target)
                listOf(near, far).forEach { it.tcpNoDelay = true }
                sockets += listOf(near, far)
                carry(near, far, up)
                carry(far, near, down)
            }
        }
    }

    private fun carry(from: Socket, to: Socket, count: AtomicLong) {
        val onTheWay = LinkedBlockingQueue<Pair<Long, ByteArray>>()
        thread(isDaemon = true) {
            val buffer = ByteArray(64 * 1024)
            runCatching {
                while (true) {
                    val read = from.getInputStream().read(buffer)
                    if (read < 0) break
                    count.addAndGet(read.toLong())
                    onTheWay.put(System.nanoTime() + millis * 1_000_000 to buffer.copyOf(read))
                }
            }
            onTheWay.put(0L to ByteArray(0))
        }
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val (due, bytes) = onTheWay.take()
                    if (bytes.isEmpty()) break
                    val wait = due - System.nanoTime()
                    if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
                    to.getOutputStream().write(bytes)
                }
            }
            to.close()
        }
    }

    override fun close() {
        server.close()
        broken = true
    }
}
