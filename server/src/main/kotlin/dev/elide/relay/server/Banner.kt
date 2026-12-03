package dev.elide.relay.server

import java.nio.file.Path

fun banner(host: String, port: Int, transport: String, data: Path, phonePin: String): String {
  val styled = colour()
  fun paint(code: String, text: String) = if (styled) "\u001b[${code}m$text\u001b[0m" else text
  fun bold(text: String) = paint("1", text)
  fun muted(text: String) = paint("2", text)
  fun light(text: String) = paint("38;2;241;245;255", text)
  fun coral(text: String) = paint("38;2;217;120;91", text)
  fun blue(text: String) = paint("38;2;148;182;254", text)
  fun link(url: String) =
    if (styled) "\u001b]8;;$url\u001b\\${paint("1;4;38;2;148;182;254", url)}\u001b]8;;\u001b\\" else url

  val shown = if (host == "0.0.0.0" || host == "::") "localhost" else host
  val base = "http://${if (':' in shown) "[$shown]" else shown}:$port"

  return listOf(
      "",
      "  ${light("●")}${coral("●")}  ${bold("Relay")}  ${muted("agent messaging")}",
      "",
      "  ${blue("➜")}  ${bold("Dashboard")}  ${link("$base/dashboard")}",
      "     ${muted("MCP")}           $base/mcp",
      "     ${muted("Phone PIN")}     $phonePin",
      "     ${muted("Machine key")}   ${data.resolve("machine.key")}",
      "     ${muted("Transport")}     $transport",
      "     ${muted("Data")}          $data",
      "",
    )
    .joinToString("\n")
}

// stdout is a pipe under `elide run`, so there is no TTY to check. Tern's Run page renders colour despite TERM=dumb.
private fun colour(): Boolean {
  fun on(name: String) =
    System.getenv(name)?.trim()?.lowercase().let { it != null && it !in setOf("", "0", "false", "off", "no") }

  val term = System.getenv("TERM")
  return when {
    on("FORCE_COLOR") || on("CLICOLOR_FORCE") -> true
    !System.getenv("NO_COLOR").isNullOrEmpty() -> false
    System.getenv("TERM_PROGRAM") == "tern" -> true
    else -> !term.isNullOrEmpty() && term != "dumb"
  }
}
