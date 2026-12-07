package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.snapEdgeDataStore: DataStore<Preferences> by preferencesDataStore(name = "snapedge_prefs")

class SnapEdgePreferences(private val context: Context) {

    private object Keys {
        val FOLDER_TREE_URI = stringPreferencesKey("folder_tree_uri")
        val FOLDER_DISPLAY_PATH = stringPreferencesKey("folder_display_path")
        val SESSION_NAME = stringPreferencesKey("session_name")
        val CAPTURE_FORMAT = stringPreferencesKey("capture_format")
        val EDGE_SIDE = stringPreferencesKey("edge_side")
        val X_FRACTION = floatPreferencesKey("x_fraction")
        val Y_FRACTION = floatPreferencesKey("y_fraction")
        val ALL_FILES_PROMPTED = booleanPreferencesKey("all_files_prompted")
        val GALLERY_TREE_URI = stringPreferencesKey("gallery_tree_uri")
        val GALLERY_DISPLAY_PATH = stringPreferencesKey("gallery_display_path")

        fun sessionCountKey(sessionName: String): Preferences.Key<Int> {
            val normalized = SafStorageHelper.sanitizeSessionName(sessionName)
                .lowercase()
                .replace(Regex("[^a-z0-9_]"), "_")
            return intPreferencesKey("shot_count_$normalized")
        }
    }

    val settingsFlow: Flow<SnapEdgeSettings> = context.snapEdgeDataStore.data.map { prefs ->
        val edge = prefs[Keys.EDGE_SIDE]?.let { raw ->
            runCatching { EdgeSide.valueOf(raw) }.getOrNull()
        } ?: EdgeSide.RIGHT

        val format = prefs[Keys.CAPTURE_FORMAT]?.let { raw ->
            runCatching { CaptureFormat.valueOf(raw) }.getOrNull()
        } ?: CaptureFormat.PNG

        val session = prefs[Keys.SESSION_NAME]?.takeIf { it.isNotBlank() } ?: "Default"
        val shotCount = prefs[Keys.sessionCountKey(session)] ?: 0

        SnapEdgeSettings(
            folderTreeUriString = prefs[Keys.FOLDER_TREE_URI],
            folderDisplayPath = prefs[Keys.FOLDER_DISPLAY_PATH] ?: "Pictures / Inkora",
            sessionName = session,
            sessionShotCount = shotCount,
            captureFormat = format,
            edgeSide = edge,
            xFraction = (prefs[Keys.X_FRACTION] ?: 0.85f).coerceIn(0f, 1f),
            yFraction = (prefs[Keys.Y_FRACTION] ?: 0.42f).coerceIn(0.08f, 0.86f),
            allFilesPrompted = prefs[Keys.ALL_FILES_PROMPTED] ?: false,
            galleryTreeUriString = prefs[Keys.GALLERY_TREE_URI],
            galleryDisplayPath = prefs[Keys.GALLERY_DISPLAY_PATH]
        )
    }

    suspend fun getSnapshot(): SnapEdgeSettings = settingsFlow.first()

    suspend fun saveFolderLocation(treeUriString: String, displayPath: String) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.FOLDER_TREE_URI] = treeUriString
            prefs[Keys.FOLDER_DISPLAY_PATH] = displayPath
        }
    }

    suspend fun saveSessionName(sessionName: String) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.SESSION_NAME] = sessionName
        }
    }

    suspend fun saveCaptureFormat(format: CaptureFormat) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.CAPTURE_FORMAT] = format.name
        }
    }

    suspend fun incrementSessionShotCount(sessionName: String): Int {
        var nextCount = 1
        context.snapEdgeDataStore.edit { prefs ->
            val key = Keys.sessionCountKey(sessionName)
            nextCount = (prefs[key] ?: 0) + 1
            prefs[key] = nextCount
        }
        return nextCount
    }

    suspend fun decrementSessionShotCount(sessionName: String) {
        context.snapEdgeDataStore.edit { prefs ->
            val key = Keys.sessionCountKey(sessionName)
            val current = prefs[key] ?: 0
            prefs[key] = (current - 1).coerceAtLeast(0)
        }
    }

    suspend fun saveBubblePosition(edgeSide: EdgeSide, xFraction: Float, yFraction: Float) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.EDGE_SIDE] = edgeSide.name
            prefs[Keys.X_FRACTION] = xFraction.coerceIn(0f, 1f)
            prefs[Keys.Y_FRACTION] = yFraction.coerceIn(0.08f, 0.86f)
        }
    }

    suspend fun setAllFilesPrompted(prompted: Boolean) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.ALL_FILES_PROMPTED] = prompted
        }
    }

    suspend fun saveGalleryFolder(treeUriString: String, displayPath: String) {
        context.snapEdgeDataStore.edit { prefs ->
            prefs[Keys.GALLERY_TREE_URI] = treeUriString
            prefs[Keys.GALLERY_DISPLAY_PATH] = displayPath
        }
    }
}
