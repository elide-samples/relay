package dev.elide.relay.server

import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.CountDownLatch
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import dev.elide.relay.engine.RelayEngine
import dev.elide.relay.engine.Reply

fun main() {
  val host = System.getenv("RELAY_HOST") ?: "127.0.0.1"
  val port = System.getenv("RELAY_PORT")?.toInt() ?: 8787
  val data = Files.createDirectories(Path.of(System.getenv("RELAY_DATA") ?: "data").toAbsolutePath().normalize())
  // Session recovery must never evict agents belonging to a second live server.
  FileChannel.open(data.resolve("server.lock"), CREATE, WRITE).use { file ->
    checkNotNull(file.tryLock()) { "Another Relay server is using $data" }.use { runServer(host, port, data) }
  }
}

private fun runServer(host: String, port: Int, data: Path) {
  val machineKey = loadMachineKey(data.resolve("machine.key"))
  val transport = Transport(System.getenv("RELAY_TRANSPORT") ?: "bemo")
  val engine = RelayEngine.open(data)
  val hub = Hub()
  val room = when (val reply = engine.request("""{"op":"machine_start"}""".encodeToByteArray())) {
    is Reply.Json -> publish(reply, hub).jsonObject
    is Reply.Failure -> error("Cannot open the machine room: ${reply.message}")
    is Reply.Image -> error("Unexpected image opening the machine room")
  }

  val server =
    embeddedServer(
      Netty,
      configure = {
        connector {
          this.host = host
          this.port = port
        }
        transport.configure(this)
      },
    ) {
      relay(engine, hub, machineKey, room)
    }

  server.start(wait = false)
  println(banner(host, port, transport.label, data, room.getValue("pin").jsonPrimitive.content))

  val stopped = CountDownLatch(1)
  Runtime.getRuntime()
    .addShutdownHook(
      Thread {
        // Close the event streams first, otherwise server.stop() sits through its whole grace period waiting on them.
        hub.closeAll()
        server.stop(500, 2000)
        transport.close()
        engine.close()
        stopped.countDown()
      }
    )

  stopped.await()
}
