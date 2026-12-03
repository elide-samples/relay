package dev.elide.relay.server

import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat

/** Called under the data-directory lock. A reader sees either no file or the complete key. */
internal fun loadMachineKey(path: Path): String {
  try {
    return Files.readString(path).trim().also {
      require(it.matches(Regex("[a-f0-9]{64}"))) { "Invalid machine key in $path" }
    }
  } catch (_: NoSuchFileException) {
    val permissions = if ("posix" in path.fileSystem.supportedFileAttributeViews()) {
      arrayOf(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    } else emptyArray()
    val temporary = Files.createTempFile(path.parent, ".machine-key-", ".tmp", *permissions)
    try {
      val key = HexFormat.of().formatHex(ByteArray(32).also(SecureRandom()::nextBytes))
      Files.writeString(temporary, "$key\n")
      Files.move(temporary, path, ATOMIC_MOVE)
      return key
    } finally {
      Files.deleteIfExists(temporary)
    }
  }
}

internal fun ApplicationCall.hasMachineKey(key: String): Boolean {
  val auth = request.headers.getAll(HttpHeaders.Authorization)?.singleOrNull() ?: return false
  if (!auth.startsWith("Bearer ", ignoreCase = true)) return false
  return MessageDigest.isEqual(key.encodeToByteArray(), auth.substring(7).encodeToByteArray())
}
