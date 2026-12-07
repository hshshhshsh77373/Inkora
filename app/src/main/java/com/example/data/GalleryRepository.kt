package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import java.io.File
import java.util.Locale

data class GalleryFolderListing(
    val displayTitle: String,
    val images: List<GalleryImageItem>
)

object GalleryRepository {

    private const val DEFAULT_ROOT_FOLDER = "Inkora"

    private val cacheSizeBytes = minOf(
        28 * 1024 * 1024,
        (Runtime.getRuntime().maxMemory() / 8L).toInt().coerceAtLeast(18 * 1024 * 1024)
    )

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun evictFromCache(uri: Uri) {
        val prefix = uri.toString()
        val snapshot = bitmapCache.snapshot().keys
        for (key in snapshot) {
            if (key.startsWith(prefix)) {
                bitmapCache.remove(key)
            }
        }
    }

    fun loadFolderImages(context: Context, settings: SnapEdgeSettings): GalleryFolderListing {
        val rememberedTree = settings.galleryTreeUriString
        if (!rememberedTree.isNullOrBlank() && SafStorageHelper.hasPersistedTreePermission(context, rememberedTree)) {
            val treeUri = Uri.parse(rememberedTree)
            val label = settings.galleryDisplayPath ?: SafStorageHelper.formatTreeUriDisplayPath(treeUri)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val directImages = querySafDirectoryImages(context, treeUri, rootDocId)
            return GalleryFolderListing(displayTitle = label, images = directImages)
        }

        // First-time gallery launch uses currently selected capture location
        val captureTree = settings.folderTreeUriString
        if (!captureTree.isNullOrBlank() && SafStorageHelper.hasPersistedTreePermission(context, captureTree)) {
            val treeUri = Uri.parse(captureTree)
            val safeSession = SafStorageHelper.sanitizeSessionName(settings.sessionName)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val sessionDocId = findSafSubfolderDocId(context.contentResolver, treeUri, rootDocId, safeSession)

            if (sessionDocId != null) {
                val sessionImages = querySafDirectoryImages(context, treeUri, sessionDocId)
                if (sessionImages.isNotEmpty()) {
                    return GalleryFolderListing(
                        displayTitle = "${settings.folderDisplayPath} / $safeSession",
                        images = sessionImages
                    )
                }
            }

            val rootImages = querySafDirectoryImages(context, treeUri, rootDocId)
            return GalleryFolderListing(
                displayTitle = settings.folderDisplayPath,
                images = rootImages
            )
        }

        // Default MediaStore Pictures / SnapEdge (+ active session fallback)
        val safeSession = SafStorageHelper.sanitizeSessionName(settings.sessionName)
        val sessionMedia = queryDefaultMediaStoreImages(context, safeSession)
        if (sessionMedia.isNotEmpty()) {
            return GalleryFolderListing(
                displayTitle = "Pictures / $DEFAULT_ROOT_FOLDER / $safeSession",
                images = sessionMedia
            )
        }

        val allSnapEdgeMedia = queryDefaultMediaStoreImages(context, null)
        return GalleryFolderListing(
            displayTitle = "Pictures / $DEFAULT_ROOT_FOLDER",
            images = allSnapEdgeMedia
        )
    }

    fun loadSampledBitmap(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        val cacheKey = "${uri}@$maxDimPx"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
            bitmapCache.remove(cacheKey)
        }

        val decoded = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcW = info.size.width.coerceAtLeast(1)
                    val srcH = info.size.height.coerceAtLeast(1)
                    val scale = minOf(maxDimPx.toFloat() / srcW, maxDimPx.toFloat() / srcH, 1f)
                    val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                    val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            } else {
                decodeBelowPie(context, uri, maxDimPx)
            }
        }.getOrNull()

        if (decoded != null && !decoded.isRecycled) {
            bitmapCache.put(cacheKey, decoded)
        }
        return decoded
    }

    private fun decodeBelowPie(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        val (w, h) = readImageBounds(context, uri)
        var inSample = 1
        while ((w / inSample) > maxDimPx * 2 || (h / inSample) > maxDimPx * 2) {
            inSample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }

    private fun findSafSubfolderDocId(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        folderName: String
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else null
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    if (docId != null && name == folderName && mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        return@use docId
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun querySafDirectoryImages(
        context: Context,
        treeUri: Uri,
        parentDocId: String
    ): List<GalleryImageItem> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val results = mutableListOf<GalleryImageItem>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val lastModMs = if (modCol >= 0) cursor.getLong(modCol) else 0L

                    if (!isImageEntry(name, mime)) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val (w, h) = readImageBounds(context, docUri)
                    results += GalleryImageItem(
                        uri = docUri,
                        name = name,
                        width = w,
                        height = h,
                        dateModifiedSeconds = lastModMs / 1000L
                    )
                }
            }
        }
        return results.sortedByDescending { it.dateModifiedSeconds }
    }

    private fun queryDefaultMediaStoreImages(
        context: Context,
        sessionFilter: String?
    ): List<GalleryImageItem> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val root = File(baseDir, DEFAULT_ROOT_FOLDER)
            val targetDir = if (!sessionFilter.isNullOrBlank()) File(root, sessionFilter) else root
            if (!targetDir.exists()) return emptyList()
            return targetDir.walkTopDown()
                .filter { it.isFile && isImageEntry(it.name, null) }
                .map { file ->
                    val uri = Uri.fromFile(file)
                    val (w, h) = readImageBounds(context, uri)
                    GalleryImageItem(
                        uri = uri,
                        name = file.name,
                        width = w,
                        height = h,
                        dateModifiedSeconds = file.lastModified() / 1000L
                    )
                }
                .sortedByDescending { it.dateModifiedSeconds }
                .toList()
        }

        val pathPrefix = if (!sessionFilter.isNullOrBlank()) {
            "${Environment.DIRECTORY_PICTURES}/$DEFAULT_ROOT_FOLDER/$sessionFilter"
        } else {
            "${Environment.DIRECTORY_PICTURES}/$DEFAULT_ROOT_FOLDER"
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("$pathPrefix%")
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"

        val results = mutableListOf<GalleryImageItem>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val wCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: "Screenshot"
                    var w = if (wCol >= 0) cursor.getInt(wCol) else 0
                    var h = if (hCol >= 0) cursor.getInt(hCol) else 0
                    val dateSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val itemUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                    if (w <= 0 || h <= 0) {
                        val bounds = readImageBounds(context, itemUri)
                        w = bounds.first
                        h = bounds.second
                    }
                    results += GalleryImageItem(
                        uri = itemUri,
                        name = name,
                        width = w,
                        height = h,
                        dateModifiedSeconds = dateSec
                    )
                }
            }
        }
        return results
    }

    private fun readImageBounds(context: Context, uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }
        return Pair(opts.outWidth.coerceAtLeast(0), opts.outHeight.coerceAtLeast(0))
    }

    private fun isImageEntry(name: String, mime: String?): Boolean {
        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) return false
        if (mime != null && mime.startsWith("image/", ignoreCase = true)) return true
        val lower = name.lowercase(Locale.US)
        return lower.endsWith(".png") ||
            lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".webp") ||
            lower.endsWith(".gif")
    }
}
