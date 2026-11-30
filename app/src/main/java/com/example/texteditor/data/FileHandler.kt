package com.example.texteditor.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

data class FileContent(val text: String, val name: String?, val crlf: Boolean, val sizeBytes: Int)

/** Baca/tulis file lewat Storage Access Framework (tanpa izin storage). */
class FileHandler(private val context: Context) {

    companion object {
        const val WARN_SIZE = 1_000_000
        const val MAX_SIZE = 5_000_000
    }

    suspend fun read(uri: Uri): FileContent = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
            ?: throw FileNotFoundException(uri.toString())

        // Decode UTF-8 secara ketat: byte tidak valid dianggap encoding tidak didukung
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val decoded = try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            throw InvalidEncodingException()
        }

        val raw = decoded.removePrefix("\uFEFF") // buang BOM
        val crlf = raw.contains("\r\n")
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        FileContent(normalized, queryName(uri), crlf, bytes.size)
    }

    /** Menulis ulang seluruh isi file; line ending CRLF dipertahankan jika aslinya CRLF. */
    suspend fun write(uri: Uri, text: String, crlf: Boolean) = withContext(Dispatchers.IO) {
        val out = if (crlf) text.replace("\n", "\r\n") else text
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw FileNotFoundException(uri.toString())
        stream.use {
            it.write(out.toByteArray(Charsets.UTF_8))
            it.flush()
        }
    }

    suspend fun displayName(uri: Uri): String? = withContext(Dispatchers.IO) { queryName(uri) }

    /** Simpan izin akses agar draf yang dipulihkan tetap bisa disimpan ke file yang sama. */
    fun takePermission(uri: Uri) {
        val resolver = context.contentResolver
        try {
            resolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
                // Penyedia file tidak mendukung izin persisten; abaikan
            }
        }
    }

    private fun queryName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: Exception) {
        null
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_SIZE) throw FileTooLargeException()
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
