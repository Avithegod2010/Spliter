package expo.modules.spliio

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal class OperationCancelledException(message: String = "Job cancelled") : Exception(message)

/** A new output whose ownership and actual name the storage adapter has confirmed. */
internal data class NewRejoinOutput<T>(val document: T, val name: String)

internal data class RejoinOutput(val name: String, val size: Long, val sha256: String, val verified: Boolean)

/** Keep the original extension and reserve a distinct name instead of overwriting. */
internal fun chooseRejoinOutputName(requested: String, existingNames: List<String>): String {
  if (requested.isBlank() || requested in setOf(".", "..") || requested.any { it == '/' || it == '\\' || it == '\u0000' }) {
    throw IOException("The original file name is invalid.")
  }
  if (existingNames.none { it.equals(requested, ignoreCase = true) }) return requested
  val dot = requested.lastIndexOf('.').takeIf { it > 0 } ?: requested.length
  val suffix = requested.substring(dot)
  val base = requested.substring(0, dot)
  for (copy in 1..999) {
    val label = if (copy == 1) "rejoined" else "rejoined $copy"
    val candidate = "$base ($label)$suffix"
    if (existingNames.none { it.equals(candidate, ignoreCase = true) }) return candidate
  }
  throw IOException("No distinct name was available in the selected folder. Choose another folder.")
}

/**
 * The adapter's createNew must mint a document owned by this attempt. If
 * ownership is uncertain, it must fail without attempting cleanup. SAF does
 * not atomically publish; this attempt's new file can be visible during copy.
 */
internal fun <T> writeVerifiedRejoin(
  partCount: Int,
  expectedSize: Long,
  expectedSha: String?,
  bufferSize: Int,
  checkCancelled: () -> Unit,
  createNew: () -> NewRejoinOutput<T>,
  writeOutput: (T) -> OutputStream?,
  readOutput: (T) -> InputStream?,
  openPart: (Int) -> InputStream?,
  discardOutput: (T) -> Boolean,
  progress: (Int, Long) -> Unit
): RejoinOutput {
  checkCancelled()
  val (output, name) = createNew()
  try {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(bufferSize)
    var bytesWritten = 0L
    checkCancelled()
    val stream = writeOutput(output) ?: throw IOException("Could not open the new output file for writing.")
    stream.use { out ->
      for (index in 0 until partCount) {
        checkCancelled()
        val part = openPart(index) ?: throw IOException("Cannot open part ${index + 1} for reading")
        part.use { input ->
          while (true) {
            checkCancelled()
            val read = input.read(buffer)
            if (read < 0) break
            if (read.toLong() > expectedSize - bytesWritten) throw IOException("Selected parts changed size during rejoin.")
            out.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            bytesWritten += read
            progress(index, bytesWritten)
          }
        }
      }
    }
    checkCancelled()
    if (bytesWritten != expectedSize) throw IOException("Selected parts changed size during rejoin.")
    val checksum = digest.digest()
    val sha256 = checksum.joinToString("") { "%02x".format(it) }
    val verified = !expectedSha.isNullOrEmpty() && sha256.equals(expectedSha, ignoreCase = true)
    if (!expectedSha.isNullOrEmpty() && !verified) {
      throw IOException("Integrity check failed — the rebuilt file does not match the original fingerprint.")
    }

    // Verify the actual stored contents, not just the bytes passed to the
    // provider. A successful stream close alone does not prove a valid copy.
    val readBack = readOutput(output) ?: throw IOException("Could not verify the saved output file.")
    readBack.use { input ->
      var bytesRead = 0L
      while (true) {
        checkCancelled()
        val read = input.read(buffer)
        if (read < 0) break
        if (read.toLong() > bytesWritten - bytesRead) throw IOException("The saved output did not match the rebuilt file.")
        digest.update(buffer, 0, read)
        bytesRead += read
      }
      if (bytesRead != bytesWritten || !checksum.contentEquals(digest.digest())) {
        throw IOException("The saved output did not match the rebuilt file.")
      }
    }
    checkCancelled()
    return RejoinOutput(name, bytesWritten, sha256, verified)
  } catch (failure: Throwable) {
    if (!runCatching { discardOutput(output) }.getOrDefault(false)) {
      val warning = "The provider could not remove the new output file. Check the selected folder for an incomplete file."
      if (failure is OperationCancelledException) throw OperationCancelledException("Job cancelled. $warning")
      throw IOException("${failure.message ?: "Rejoin failed."} $warning", failure)
    }
    throw failure
  }
}
