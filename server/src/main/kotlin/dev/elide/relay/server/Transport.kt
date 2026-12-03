package dev.elide.relay.server

import dev.elide.bemo.transport.DriverSelection
import dev.elide.bemo.transport.FfmTransportNative
import dev.elide.bemo.transport.NativeIoHandler
import dev.elide.bemo.transport.NativeServerSocketChannel
import dev.elide.bemo.transport.Workload
import io.ktor.server.netty.NettyApplicationEngine
import io.netty.channel.ChannelHandler
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.MultiThreadIoEventLoopGroup

class Transport(kind: String) : AutoCloseable {
  private val binding: FfmTransportNative? =
    when (kind) {
      "bemo" -> FfmTransportNative()
      "netty" -> null
      else -> error("RELAY_TRANSPORT must be bemo or netty")
    }

  // Lazy because Bemo only picks its driver once the server is starting.
  val label: String by lazy {
    if (binding == null) "Netty" else "Bemo (${DriverSelection.observed()?.describe() ?: "driver not chosen"})"
  }

  fun configure(configuration: NettyApplicationEngine.Configuration) {
    val binding = binding ?: return

    configuration.shareWorkGroup = true
    configuration.enableHttp2 = false

    configuration.configureBootstrap = {
      val factory = NativeIoHandler.newFactory(binding, 0, 256, 64L * 1024 * 1024)
      group(MultiThreadIoEventLoopGroup(1, factory), MultiThreadIoEventLoopGroup(2, factory))
      channelFactory { NativeServerSocketChannel() }
    }

    configuration.channelPipelineConfig = { addFirst("deferred-read", DeferredRead) }
  }

  override fun close() {
    binding?.let { Workload.close(it, Workload.DEFAULT) }
  }
}

// Bemo 0.5.0 can deliver buffered bytes from inside read(). Ktor calls read() in channelActive before it has
// installed its HTTP/1 body handler, so without deferring the read the first request body can get lost.
@ChannelHandler.Sharable
private object DeferredRead : ChannelOutboundHandlerAdapter() {
  override fun read(ctx: ChannelHandlerContext) {
    ctx.executor().execute { ctx.read() }
  }
}
