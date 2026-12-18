package expo.modules.spliio

import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RejoinOutputTest {
  @get:Rule val temp = TemporaryFolder()

  private val oldBytes = "existing user output".toByteArray()
  private val parts = listOf("small ".toByteArray(), "test".toByteArray())
  private val joined = parts.reduce { first, second -> first + second }
  private val hash = MessageDigest.getInstance("SHA-256").digest(joined).joinToString("") { "%02x".format(it) }
  private val folder get() = temp.root.toPath()
  private val existing get() = folder.resolve("draft.txt")
  private val copy get() = folder.resolve("draft (rejoined).txt")

  private fun fixture(
    expectedSize: Long = joined.size.toLong(),
    expectedSha: String? = hash,
    write: (Path) -> OutputStream = { Files.newOutputStream(it) },
    readBack: (Path) -> java.io.InputStream = { Files.newInputStream(it) },
    discard: (Path) -> Boolean = { Files.deleteIfExists(it) },
    checkCancelled: () -> Unit = {},
    count: (Int, Long) -> Unit = { _, _ -> }
  ): RejoinOutput {
    Files.write(existing, oldBytes)
    val name = chooseRejoinOutputName("draft.txt", listOf(existing.fileName.toString()))
    return writeVerifiedRejoin(
      partCount = parts.size,
      expectedSize = expectedSize,
      expectedSha = expectedSha,
      bufferSize = 3,
      checkCancelled = checkCancelled,
      createNew = { NewRejoinOutput(Files.createFile(folder.resolve(name)), name) },
      writeOutput = write,
      readOutput = readBack,
      openPart = { parts[it].inputStream() },
      discardOutput = discard,
      progress = count
    )
  }

  @Test fun existingFileIsUnchangedAndDistinctOutputVerifies() {
    val result = fixture()
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertArrayEquals(joined, Files.readAllBytes(copy))
    assertEquals("draft (rejoined).txt", result.name)
    assertEquals(joined.size.toLong(), result.size)
    assertEquals(hash, result.sha256)
    assertTrue(result.verified)
  }

  @Test fun absenceOfManifestDoesNotClaimOriginalContentVerified() {
    val result = fixture(expectedSha = null)
    assertArrayEquals(joined, Files.readAllBytes(copy))
    assertFalse(result.verified)
  }

  @Test fun collisionNamePreservesExtensionAndHandlesCaseAndExistingCopies() {
    assertEquals(
      "draft (rejoined 2).txt",
      chooseRejoinOutputName("draft.txt", listOf("DRAFT.TXT", "draft (Rejoined).txt"))
    )
    assertEquals(".draft (rejoined)", chooseRejoinOutputName(".draft", listOf(".draft")))
  }

  @Test fun actualSizeMismatchDiscardsOnlyNewOutput() {
    assertThrows(IOException::class.java) { fixture(expectedSize = joined.size.toLong() + 1) }
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertFalse(Files.exists(copy))
  }

  @Test fun manifestMismatchDiscardsOnlyNewOutput() {
    assertThrows(IOException::class.java) { fixture(expectedSha = "not matching the test file") }
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertFalse(Files.exists(copy))
  }

  @Test fun providerWriteFailureDiscardsOnlyNewOutput() {
    assertThrows(IOException::class.java) {
      fixture(write = { path ->
        object : FilterOutputStream(Files.newOutputStream(path)) {
          override fun write(bytes: ByteArray, offset: Int, length: Int) {
            out.write(bytes, offset, 1)
            throw IOException("synthetic write failure")
          }
        }
      })
    }
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertFalse(Files.exists(copy))
  }

  @Test fun corruptSavedCopyIsRejectedEvenWhenSourceDigestMatches() {
    assertThrows(IOException::class.java) {
      fixture(readBack = { path ->
        Files.write(path, "unexpected".toByteArray())
        Files.newInputStream(path)
      })
    }
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertFalse(Files.exists(copy))
  }

  @Test fun cancellationDuringCopyRemovesOnlyNewOutput() {
    var cancelled = false
    assertThrows(OperationCancelledException::class.java) {
      fixture(checkCancelled = { if (cancelled) throw OperationCancelledException() }, count = { _, _ ->
        cancelled = true
      })
    }
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertFalse(Files.exists(copy))
  }

  @Test fun cleanupFailureCannotPromiseTheIncompleteFileWasRemoved() {
    val error = assertThrows(IOException::class.java) {
      fixture(expectedSize = joined.size.toLong() + 1, discard = { false })
    }
    assertTrue(error.message.orEmpty().contains("incomplete file"))
    assertArrayEquals(oldBytes, Files.readAllBytes(existing))
    assertTrue(Files.exists(copy))
  }
}
