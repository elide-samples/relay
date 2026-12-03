package dev.elide.relay.server

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.Channel

class Hub {
  private val byUser = ConcurrentHashMap<Long, MutableSet<Channel<String>>>()

  val online: Int
    get() = byUser.values.count { it.isNotEmpty() }

  fun open(userId: Long): Channel<String> {
    val channel = Channel<String>(64)
    byUser.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(channel)

    return channel
  }

  fun close(userId: Long, channel: Channel<String>) {
    channel.close()
    byUser.computeIfPresent(userId) { _, set -> set.apply { remove(channel) }.ifEmpty { null } }
  }

  // A client that can't keep up is disconnected so events never queue up without limit. It reloads when it reconnects.
  fun send(userIds: List<Long>, event: String) {
    for (userId in userIds) {
      byUser[userId]?.forEach { channel -> if (channel.trySend(event).isFailure) channel.close() }
    }
  }

  fun closeAll() {
    byUser.values.forEach { set -> set.forEach { it.close() } }
  }
}
