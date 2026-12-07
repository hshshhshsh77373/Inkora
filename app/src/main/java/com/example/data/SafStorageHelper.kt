package com.example.data

import android.content.ClipData
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale

object SafStorageHelper {

    private const val DEFAULT_ROOT_FOLDER = "Inkora"
    private const val GOOGLE_FILES_PACKAGE = "com.google.android.apps.nbu.files"
    private const val GOOGLE_DOCS_UI_PACKAGE = "com.google.android.documentsui"
    private const val AOSP_DOCS_UI_PACKAGE = "com.android.documentsui"

    fun sanitizeSessionName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim('.', ' ')
        return cleaned.ifBlank { "Default" }
    }

    fun buildSequentialFileName(
        rawSessionName: String,
        shotNumber: Int,
        format: CaptureFormat
    ): String {
        val safeSession = sanitizeSessionName(rawSessionName).replace(' ', '_')
        val padded = String.format(Locale.US, "%03d", shotNumber.coerceAtLeast(1))
        return "${safeSession}_$padded.${format.extension}"
    }

    fun formatTreeUriDisplayPath(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return treeUri.lastPathSegment ?: "Selected Folder"

        val parts = docId.split(":", limit = 2)
        val volume = parts.firstOrNull().orEmpty()
        val relPath = parts.getOrNull(1).orEmpty().trim('/')

        val rootLabel = if (volume.equals("primary", ignoreCase = true)) {
            "Internal"
        } else {
            volume.ifBlank { "Storage" }
        }
        return if (relPath.isBlank()) {
            rootLabel
        } else {
            "$rootLabel / ${relPath.replace("/", " / ")}"
        }
    }

    fun hasPersistedTreePermission(context: Context, treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        val uri = Uri.parse(treeUriString)
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isWritePermission && it.isReadPermission
        }
    }

    fun createSessionFolderNow(
        context: Context,
        treeUriString: String?,
        rawSessionName: String
    ): Result<String> {
        val safeName = sanitizeSessionName(rawSessionName)
        return runCatching {
            if (!treeUriString.isNullOrBlank() && hasPersistedTreePermission(context, treeUriString)) {
                val treeUri = Uri.parse(treeUriString)
                ensureSafSubfolder(context.contentResolver, treeUri, safeName)
                    ?: error("Could not create folder $safeName in selected directory")
                val baseDisplay = formatTreeUriDisplayPath(treeUri)
                "$baseDisplay / $safeName"
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    val target = File(File(base, DEFAULT_ROOT_FOLDER), safeName)
                    if (!target.exists()) target.mkdirs()
                }
                "Pictures / $DEFAULT_ROOT_FOLDER / $safeName"
            }
        }
    }

    fun saveScreenshotBitmap(
        context: Context,
        bitmap: Bitmap,
        treeUriString: String?,
        rawSessionName: String,
        shotNumber: Int,
        format: CaptureFormat
    ): Result<SavedCaptureResult> {
        val safeSession = sanitizeSessionName(rawSessionName)
        val fileName = buildSequentialFileName(safeSession, shotNumber, format)

        return runCatching {
            val thumbnail = createPreviewThumbnail(bitmap)

            if (!treeUriString.isNullOrBlank() && hasPersistedTreePermission(context, treeUriString)) {
                val treeUri = Uri.parse(treeUriString)
                val folderUri = ensureSafSubfolder(context.contentResolver, treeUri, safeSession)
                    ?: DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri)
                    )
                val fileUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    folderUri,
                    format.mimeType,
                    fileName
                ) ?: error("Failed to create file in selected folder")

                context.contentResolver.openOutputStream(fileUri)?.use { out ->
                    compressBitmap(bitmap, format, out)
                } ?: error("Unable to open output stream for $fileUri")

                SavedCaptureResult(
                    uri = fileUri,
                    fileName = fileName,
                    displayPath = "${formatTreeUriDisplayPath(treeUri)} / $safeSession",
                    format = format,
                    thumbnail = thumbnail
                )
            } else {
                val savedUri = saveToDefaultMediaStore(context, bitmap, safeSession, fileName, format)
                SavedCaptureResult(
                    uri = savedUri,
                    fileName = fileName,
                    displayPath = "Pictures / $DEFAULT_ROOT_FOLDER / $safeSession",
                    format = format,
                    thumbnail = thumbnail
                )
            }
        }
    }

    private fun createPreviewThumbnail(source: Bitmap): Bitmap? {
        return runCatching {
            val maxDim = 720
            val ratio = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
            val w = (source.width * ratio).toInt().coerceAtLeast(1)
            val h = (source.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, w, h, true)
        }.getOrNull()
    }

    private fun compressBitmap(bitmap: Bitmap, format: CaptureFormat, out: OutputStream) {
        val ok = when (format) {
            CaptureFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            CaptureFormat.WEBP -> {
                val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bitmap.compress(webpFormat, 88, out)
            }
            CaptureFormat.JPG -> bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        if (!ok) error("Bitmap compression failed for ${format.label}")
    }

    private fun saveToDefaultMediaStore(
        context: Context,
        bitmap: Bitmap,
        sessionName: String,
        fileName: String,
        format: CaptureFormat
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_PICTURES}/$DEFAULT_ROOT_FOLDER/$sessionName"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert returned null")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    compressBitmap(bitmap, format, out)
                } ?: error("Failed to open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                return itemUri
            } catch (t: Throwable) {
                resolver.delete(itemUri, null, null)
                throw t
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: context.filesDir
            val sessionDir = File(File(baseDir, DEFAULT_ROOT_FOLDER), sessionName)
            if (!sessionDir.exists()) sessionDir.mkdirs()
            val outFile = File(sessionDir, fileName)
            FileOutputStream(outFile).use { out ->
                compressBitmap(bitmap, format, out)
            }
            return Uri.fromFile(outFile)
        }
    }

    fun deleteCapturedUri(context: Context, uri: Uri): Boolean {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            return runCatching { uri.path?.let { File(it).delete() } ?: false }.getOrDefault(false)
        }

        // SAF document URIs must be deleted via DocumentsContract.deleteDocument first
        if (DocumentsContract.isDocumentUri(context, uri)) {
            val docDeleted = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }.getOrDefault(false)
            if (docDeleted) return true
        }

        // MediaStore content:// URIs (and fallback physical file delete when MANAGE_EXTERNAL_STORAGE is granted)
        val filePathBeforeDelete = resolveMediaStoreFilePath(context, uri)
        val mediaDeleted = runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
        if (mediaDeleted) return true

        if (!filePathBeforeDelete.isNullOrBlank()) {
            val file = File(filePathBeforeDelete)
            if (file.exists() && runCatching { file.delete() }.getOrDefault(false)) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                return true
            }
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun resolveMediaStoreFilePath(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    fun openCapturedUri(context: Context, result: SavedCaptureResult): Boolean {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.uri, result.format.mimeType)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    fun shareCapturedUri(context: Context, result: SavedCaptureResult): Boolean {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.format.mimeType
            putExtra(Intent.EXTRA_STREAM, result.uri)
            clipData = ClipData.newUri(context.contentResolver, result.fileName, result.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${result.fileName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun ensureSafSubfolder(
        resolver: ContentResolver,
        treeUri: Uri,
        folderName: String
    ): Uri? {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) else null
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                if (docId != null &&
                    name == folderName &&
                    mime == DocumentsContract.Document.MIME_TYPE_DIR
                ) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }

        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return DocumentsContract.createDocument(
            resolver,
            rootUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            folderName
        )
    }

    fun openFolderInGoogleFiles(
        context: Context,
        treeUriString: String?,
        rawSessionName: String
    ): Boolean {
        val safeSession = sanitizeSessionName(rawSessionName)
        val targetUri: Uri = if (!treeUriString.isNullOrBlank() && hasPersistedTreePermission(context, treeUriString)) {
            val treeUri = Uri.parse(treeUriString)
            runCatching {
                ensureSafSubfolder(context.contentResolver, treeUri, safeSession)
            }.getOrNull() ?: DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
        } else {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:${Environment.DIRECTORY_PICTURES}/$DEFAULT_ROOT_FOLDER/$safeSession"
            )
        }

        val pm = context.packageManager
        val candidatePackages = listOf(
            GOOGLE_FILES_PACKAGE,
            GOOGLE_DOCS_UI_PACKAGE,
            AOSP_DOCS_UI_PACKAGE,
            null
        )

        for (pkg in candidatePackages) {
            val viewDirIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(targetUri, DocumentsContract.Document.MIME_TYPE_DIR)
                if (pkg != null) setPackage(pkg)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            if (viewDirIntent.resolveActivity(pm) != null) {
                val launched = runCatching {
                    context.startActivity(viewDirIntent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }

        val googleFilesLaunch = pm.getLaunchIntentForPackage(GOOGLE_FILES_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (googleFilesLaunch != null) {
            val launched = runCatching {
                context.startActivity(googleFilesLaunch)
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        val galleryFallback = Intent(Intent.ACTION_VIEW).apply {
            data = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(galleryFallback)
            true
        }.getOrDefault(false)
    }
}
