package dev.elide.relay.app

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.elide.relay.ui.state.RelayStore
import dev.elide.relay.ui.theme.RelayFonts

/** The activity and service share a store so recreating the activity doesn't interrupt the stream. */
object Relay {
  private class Instance(val host: AndroidHost, val store: RelayStore)

  private var instance: Instance? = null

  val fonts =
    RelayFonts(
      heading = FontFamily(Font(R.font.bricolage_text, FontWeight.SemiBold)),
      display = FontFamily(Font(R.font.bricolage_display, FontWeight.SemiBold)),
      body =
        FontFamily(
          Font(R.font.figtree_regular, FontWeight.Normal),
          Font(R.font.figtree_semibold, FontWeight.SemiBold),
          Font(R.font.figtree_bold, FontWeight.Bold),
        ),
    )

  fun store(context: Context): RelayStore = instance(context).store

  fun host(context: Context): AndroidHost = instance(context).host

  private fun instance(context: Context): Instance =
    instance
      ?: run {
        val app = context.applicationContext
        val host = AndroidHost(app)

        Instance(host, RelayStore(host, app.getString(R.string.server_url))).also {
          instance = it
          it.store.start()
        }
      }
}
