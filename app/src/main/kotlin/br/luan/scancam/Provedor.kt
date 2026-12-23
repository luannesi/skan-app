package br.luan.scancam

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.size
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Entrega a outros apps somente os arquivos exportados (cache/saida), e somente leitura. */
class Provedor : ContentProvider() {
    private fun arquivo(uri: Uri): File {
        val partes = uri.pathSegments
        val contexto = context
        if (partes.size != 2 || contexto == null) throw FileNotFoundException()
        val base = pasta(contexto).canonicalFile
        val f =
            try {
                File(File(base, partes[0]), partes[1]).canonicalFile
            } catch (_: IOException) {
                throw FileNotFoundException()
            }
        if (!f.path.startsWith(base.path + File.separator) || !f.isFile) throw FileNotFoundException()
        return f
    }

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(arquivo(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = if (uri.lastPathSegment.orEmpty().endsWith(".pdf")) "application/pdf" else "image/jpeg"

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? {
        val f =
            try {
                arquivo(uri)
            } catch (_: FileNotFoundException) {
                return null
            }
        val colunas = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val linha =
            colunas.map<String, Any?> {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> f.name
                    OpenableColumns.SIZE -> f.length()
                    else -> null
                }
            }
        return MatrixCursor(colunas, 1).apply { addRow(linha) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        fun pasta(contexto: Context) = File(contexto.cacheDir, "saida").apply { mkdirs() }

        fun uri(contexto: Context, f: File): Uri =
            Uri
                .Builder()
                .scheme("content")
                .authority("${contexto.packageName}.arquivos")
                .appendPath(f.parentFile?.name)
                .appendPath(f.name)
                .build()
    }
}
