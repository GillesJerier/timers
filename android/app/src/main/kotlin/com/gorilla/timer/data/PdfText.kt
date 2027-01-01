package com.gorilla.timer.data

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.annotation.RequiresApi
import com.gorilla.timer.core.Limits
import com.gorilla.timer.core.TooLargeException
import com.gorilla.timer.core.copyAtMost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

data class PdfText(val name: String, val pages: Int, val text: String)

/** Its message is meant to be shown as is. */
class PdfReadException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Reads the text of a PDF with Android's own reader: nothing leaves the phone. */
object PdfTextReader {
    suspend fun read(context: Context, uri: Uri): PdfText = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            throw PdfReadException("Reading a PDF needs Android 15 or newer.")
        }
        // The reader needs to move around in the file, which a shared document doesn't always allow.
        val copy = File.createTempFile("week", ".pdf", context.cacheDir)
        try {
            try {
                (context.contentResolver.openInputStream(uri) ?: throw IOException("No content")).use { input ->
                    copy.outputStream().use { copyAtMost(input, it, Limits.MAX_FILE_BYTES) }
                }
            } catch (e: TooLargeException) {
                throw PdfReadException("This file is too large to be a training week (over ${Limits.MAX_FILE_BYTES / (1024 * 1024)} MB).", e)
            } catch (e: IOException) {
                throw PdfReadException("This file can't be opened. Save it on your phone, then try again.", e)
            } catch (e: SecurityException) {
                throw PdfReadException("The other app no longer gives access to this file. Share it again.", e)
            }
            try {
                extract(displayName(context, uri), copy)
            } catch (e: SecurityException) {
                throw PdfReadException("This PDF is protected by a password.", e)
            } catch (e: IOException) {
                throw PdfReadException("This file isn't a readable PDF.", e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PdfReadException) {
            throw e
        } catch (e: Exception) {
            throw PdfReadException("This PDF can't be read (${e.javaClass.simpleName}).", e)
        } finally {
            copy.delete()
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun extract(name: String, file: File): PdfText =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { pdf ->
                if (pdf.pageCount > Limits.MAX_PDF_PAGES) {
                    throw PdfReadException("This PDF has ${pdf.pageCount} pages: too many for a training week.")
                }
                val text = StringBuilder()
                for (i in 0 until pdf.pageCount) {
                    coroutineContext.ensureActive()
                    pdf.openPage(i).use { page -> page.textContents.forEach { text.append(it.text).append('\n') } }
                    if (text.length > Limits.MAX_PDF_CHARS) throw PdfReadException("This PDF holds too much text for a training week.")
                }
                PdfText(name, pdf.pageCount, text.toString())
            }
        }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: "PDF"
}
