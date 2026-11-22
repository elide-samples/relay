package relay.server

import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import relay.engine.RelayEngine

fun main() {
  val host = System.getenv("RELAY_HOST") ?: "127.0.0.1"
  val port = System.getenv("RELAY_PORT")?.toInt() ?: 8787
  val data = Path.of(System.getenv("RELAY_DATA") ?: "data").toAbsolutePath().normalize()
  val webRoot =
    (System.getenv("RELAY_WEB")?.let { listOf(it) } ?: listOf("../web/.dev/sites/site", "web/.dev/sites/site"))
      .map { Path.of(it).toAbsolutePath().normalize() }
      .firstOrNull { Files.isDirectory(it) }

  val transport = Transport(System.getenv("RELAY_TRANSPORT") ?: "bemo")
  val engine = RelayEngine.open(data)
  val hub = Hub()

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
      relay(engine, hub, webRoot)
    }

  server.start(wait = false)
  println(banner(host, port, transport.label, data, webRoot))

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
