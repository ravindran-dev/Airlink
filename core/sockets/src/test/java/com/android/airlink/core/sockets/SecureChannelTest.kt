package com.android.airlink.core.sockets

import com.android.airlink.core.crypto.CryptoEngineImpl
import com.android.airlink.core.sockets.connection.SecureChannel
import com.android.airlink.core.sockets.protocol.AckPayload
import com.android.airlink.core.sockets.protocol.PacketType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket

class SecureChannelTest {

    private val cryptoEngine = CryptoEngineImpl()

    @Test
    fun testSecureChannelHandshakeAndDataTransfer() = runBlocking(Dispatchers.IO) {
        // 1. Create a local loopback server socket on a dynamic port
        val serverSocket = ServerSocket(0)
        val port = serverSocket.localPort

        // 2. Start receiver (Server) async
        val serverDeferred = async {
            val clientSocket = serverSocket.accept()
            val serverChannel = SecureChannel(clientSocket, cryptoEngine)
            
            // Perform handshake on receiver side
            val handshakeSuccess = serverChannel.performServerHandshake(
                myDeviceId = "bob-device-id",
                myDeviceName = "Bob's Phone",
                myDeviceModel = "Pixel 8",
                appVersion = 1,
                acceptConnection = true
            )
            
            assertTrue(handshakeSuccess)
            assertEquals("alice-device-id", serverChannel.remoteDeviceId)
            assertEquals("Alice's Phone", serverChannel.remoteDeviceName)

            // Read encrypted message from Alice
            val ack = serverChannel.readJson(PacketType.ACK, AckPayload.serializer())
            assertEquals("transfer-job-123", ack.jobId)
            assertTrue(ack.accepted)

            // Send encrypted response back
            val responseAck = AckPayload(accepted = true, jobId = "transfer-job-123", fileIndex = 0, chunkIndex = 42)
            serverChannel.writeJson(PacketType.ACK, responseAck, AckPayload.serializer())

            serverChannel.close()
            clientSocket.close()
        }

        // 3. Connect client (Sender)
        val clientSocket = Socket("localhost", port)
        val clientChannel = SecureChannel(clientSocket, cryptoEngine)

        // Perform handshake on sender side
        val handshakeSuccess = clientChannel.performClientHandshake(
            myDeviceId = "alice-device-id",
            myDeviceName = "Alice's Phone",
            myDeviceModel = "Pixel 8 Pro",
            appVersion = 1
        )

        assertTrue(handshakeSuccess)
        assertEquals("bob-device-id", clientChannel.remoteDeviceId)
        assertEquals("Bob's Phone", clientChannel.remoteDeviceName)

        // Send encrypted message to Bob
        val requestAck = AckPayload(accepted = true, jobId = "transfer-job-123")
        clientChannel.writeJson(PacketType.ACK, requestAck, AckPayload.serializer())

        // Read encrypted response from Bob
        val response = clientChannel.readJson(PacketType.ACK, AckPayload.serializer())
        assertTrue(response.accepted)
        assertEquals(0, response.fileIndex)
        assertEquals(42, response.chunkIndex)

        // Cleanup
        clientChannel.close()
        clientSocket.close()
        serverDeferred.await()
        serverSocket.close()
    }

    @Test
    fun peerCheckKeepsDataAndNoticesDisconnect() = runBlocking(Dispatchers.IO) {
        ServerSocket(0).use { server ->
            val client = async { SecureChannel(Socket("localhost", server.localPort), cryptoEngine) }
            val receiver = SecureChannel(server.accept(), cryptoEngine)
            val sender = client.await()
            val handshake = async { receiver.performServerHandshake("bob", "Bob", "Pixel", 1) }
            assertTrue(sender.performClientHandshake("alice", "Alice", "Pixel", 1))
            assertTrue(handshake.await())

            assertFalse("idle but connected", receiver.isPeerGone(50))

            sender.writeJson(PacketType.ACK, AckPayload(true, "job"), AckPayload.serializer())
            assertFalse("data waiting", receiver.isPeerGone(1000))
            assertEquals("job", receiver.readJson(PacketType.ACK, AckPayload.serializer()).jobId)

            sender.close()
            assertTrue("disconnected", receiver.isPeerGone(1000))
            receiver.close()
        }
    }

    @Test
    fun refusedHandshakeIsReportedToSender() = runBlocking(Dispatchers.IO) {
        ServerSocket(0).use { server ->
            val client = async { SecureChannel(Socket("localhost", server.localPort), cryptoEngine) }
            val receiver = SecureChannel(server.accept(), cryptoEngine)
            val sender = client.await()
            val handshake = async { receiver.performServerHandshake("bob", "Bob", "Pixel", 1, acceptConnection = false) }
            assertFalse(sender.performClientHandshake("alice", "Alice", "Pixel", 1))
            assertTrue(sender.rejectedByPeer)
            assertFalse(handshake.await())
            sender.close()
            receiver.close()
        }
    }
}
