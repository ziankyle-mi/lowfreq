package dev.ziankyle.lowfreq.core.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.ziankyle.lowfreq.core.data.recommendation.PlayEvent
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.ThemePolarity
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class LowfreqDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {
    private val _changes = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 16)
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    init {
        setWriteAheadLoggingEnabled(true)
        _changes.tryEmit(Unit)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE tracks (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL DEFAULT '',
                duration_ms INTEGER NOT NULL DEFAULT 0,
                thumbnail_url TEXT NOT NULL DEFAULT '',
                is_explicit INTEGER NOT NULL DEFAULT 0,
                is_liked INTEGER NOT NULL DEFAULT 0,
                download_status TEXT NOT NULL DEFAULT 'NONE',
                download_progress INTEGER NOT NULL DEFAULT 0,
                local_path TEXT,
                file_size_bytes INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL DEFAULT 0,
                last_played_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                track_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, track_id),
                FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
                FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE lyrics_cache (
                track_id TEXT PRIMARY KEY NOT NULL,
                synced_lrc TEXT NOT NULL DEFAULT '',
                plain_lyrics TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT 'lrclib',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE search_history (
                query TEXT PRIMARY KEY NOT NULL,
                searched_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE prefs (
                pref_key TEXT PRIMARY KEY NOT NULL,
                pref_value TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE play_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id TEXT NOT NULL,
                artist TEXT NOT NULL,
                played_at INTEGER NOT NULL,
                mode TEXT NOT NULL DEFAULT 'all',
                FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_tracks_last_played ON tracks(last_played_at DESC)")
        db.execSQL("CREATE INDEX idx_tracks_liked ON tracks(is_liked)")
        db.execSQL("CREATE INDEX idx_tracks_download ON tracks(download_status)")
        db.execSQL("CREATE INDEX idx_playlist_tracks_order ON playlist_tracks(playlist_id, position)")
        db.execSQL("CREATE INDEX idx_play_events_time ON play_events(played_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS play_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    track_id TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    played_at INTEGER NOT NULL,
                    mode TEXT NOT NULL DEFAULT 'all',
                    FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_play_events_time ON play_events(played_at DESC)")
            db.execSQL(
                """
                INSERT INTO play_events (track_id, artist, played_at, mode)
                SELECT id, artist, last_played_at, 'all'
                FROM tracks
                WHERE last_played_at > 0
                ORDER BY last_played_at DESC
                LIMIT $MAX_PLAY_EVENTS
                """.trimIndent(),
            )
        } else if (oldVersion < 3) {
            db.execSQL("ALTER TABLE play_events ADD COLUMN mode TEXT NOT NULL DEFAULT 'all'")
        }
    }

    private fun notifyChanged() {
        _changes.tryEmit(Unit)
    }

    // --- Tracks ---

    fun upsertTrack(track: Track) {
        val db = writableDatabase
        val existing = getTrack(track.id)
        val cv = ContentValues().apply {
            put("id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album.ifBlank { existing?.album.orEmpty() })
            put("duration_ms", if (track.durationMs > 0L) track.durationMs else (existing?.durationMs ?: 0L))
            put("thumbnail_url", track.thumbnailUrl.ifBlank { existing?.thumbnailUrl.orEmpty() })
            put("is_explicit", if (track.isExplicit || existing?.isExplicit == true) 1 else 0)
            put("is_liked", if (existing != null) (if (existing.isLiked) 1 else 0) else (if (track.isLiked) 1 else 0))
            put("download_status", (existing?.downloadStatus ?: track.downloadStatus).name)
            put("download_progress", existing?.downloadProgress ?: track.downloadProgress)
            put("local_path", existing?.localPath ?: track.localPath)
            put("file_size_bytes", existing?.fileSizeBytes ?: track.fileSizeBytes)
            put("added_at", existing?.addedAt?.takeIf { it > 0L } ?: System.currentTimeMillis())
            put("last_played_at", maxOf(existing?.lastPlayedAt ?: 0L, track.lastPlayedAt))
        }
        db.insertWithOnConflict("tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    fun getTrack(id: String): Track? {
        readableDatabase.rawQuery("SELECT * FROM tracks WHERE id = ?", arrayOf(id)).use { c ->
            return if (c.moveToFirst()) c.toTrack() else null
        }
    }

    fun markPlayed(track: Track, mode: String = "all") {
        val now = System.currentTimeMillis()
        upsertTrack(track)
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("last_played_at", now)
        }
        db.update("tracks", cv, "id = ?", arrayOf(track.id))

        val eventCv = ContentValues().apply {
            put("track_id", track.id)
            put("artist", track.artist)
            put("played_at", now)
            put("mode", mode)
        }
        db.insert("play_events", null, eventCv)
        db.execSQL(
            """
            DELETE FROM play_events
            WHERE id NOT IN (
                SELECT id FROM play_events ORDER BY played_at DESC LIMIT $MAX_PLAY_EVENTS
            )
            """.trimIndent(),
        )
        notifyChanged()
    }

    fun getRecentPlayEvents(limit: Int = 120): List<PlayEvent> {
        val events = mutableListOf<PlayEvent>()
        readableDatabase.rawQuery(
            "SELECT track_id, artist, played_at, mode FROM play_events ORDER BY played_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                events += PlayEvent(
                    trackId = c.getString(0),
                    artist = c.getString(1),
                    playedAt = c.getLong(2),
                    mode = c.getString(3),
                )
            }
        }
        return events
    }

    fun getAllPlaylistTracks(): List<Track> = queryTracks(
        """
        SELECT DISTINCT t.* FROM tracks t
        JOIN playlist_tracks pt ON pt.track_id = t.id
        ORDER BY t.added_at DESC
        """.trimIndent(),
        emptyArray(),
    )

    fun toggleLike(track: Track): Boolean {
        upsertTrack(track)
        val current = getTrack(track.id)?.isLiked ?: false
        val next = !current
        val cv = ContentValues().apply { put("is_liked", if (next) 1 else 0) }
        writableDatabase.update("tracks", cv, "id = ?", arrayOf(track.id))
        notifyChanged()
        return next
    }

    fun updateDownloadState(
        trackId: String,
        status: DownloadStatus,
        progress: Int = 0,
        localPath: String? = null,
        fileSizeBytes: Long = 0L,
    ) {
        val cv = ContentValues().apply {
            put("download_status", status.name)
            put("download_progress", progress)
            if (status == DownloadStatus.NONE) {
                putNull("local_path")
                put("file_size_bytes", 0L)
            } else {
                if (localPath != null) put("local_path", localPath)
                if (fileSizeBytes > 0L) put("file_size_bytes", fileSizeBytes)
            }
        }
        writableDatabase.update("tracks", cv, "id = ?", arrayOf(trackId))
        notifyChanged()
    }

    fun getRecentTracks(limit: Int = 20): List<Track> = queryTracks(
        "SELECT * FROM tracks WHERE last_played_at > 0 ORDER BY last_played_at DESC LIMIT ?",
        arrayOf(limit.toString()),
    )

    fun getLikedTracks(): List<Track> = queryTracks(
        "SELECT * FROM tracks WHERE is_liked = 1 ORDER BY added_at DESC",
        emptyArray(),
    )

    fun getDownloadedTracks(): List<Track> = queryTracks(
        "SELECT * FROM tracks WHERE download_status IN ('COMPLETE', 'DOWNLOADING', 'QUEUED') ORDER BY added_at DESC",
        emptyArray(),
    )

    fun getTotalDownloadedBytes(): Long {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(file_size_bytes), 0) FROM tracks WHERE download_status = 'COMPLETE'",
            emptyArray(),
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun getAllKnownTracksMap(): Map<String, Track> = queryTracks(
        "SELECT * FROM tracks",
        emptyArray(),
    ).associateBy { it.id }

    private fun queryTracks(sql: String, args: Array<String>): List<Track> {
        val result = mutableListOf<Track>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                result += c.toTrack()
            }
        }
        return result
    }

    private fun Cursor.toTrack(): Track = Track(
        id = getString(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        artist = getString(getColumnIndexOrThrow("artist")),
        album = getString(getColumnIndexOrThrow("album")),
        durationMs = getLong(getColumnIndexOrThrow("duration_ms")),
        thumbnailUrl = getString(getColumnIndexOrThrow("thumbnail_url")),
        isExplicit = getInt(getColumnIndexOrThrow("is_explicit")) == 1,
        isLiked = getInt(getColumnIndexOrThrow("is_liked")) == 1,
        downloadStatus = runCatching {
            DownloadStatus.valueOf(getString(getColumnIndexOrThrow("download_status")))
        }.getOrDefault(DownloadStatus.NONE),
        downloadProgress = getInt(getColumnIndexOrThrow("download_progress")),
        localPath = getString(getColumnIndexOrThrow("local_path")),
        fileSizeBytes = getLong(getColumnIndexOrThrow("file_size_bytes")),
        addedAt = getLong(getColumnIndexOrThrow("added_at")),
        lastPlayedAt = getLong(getColumnIndexOrThrow("last_played_at")),
    )

    // --- Playlists ---

    fun createPlaylist(name: String, description: String = ""): Long {
        val cv = ContentValues().apply {
            put("name", name.trim())
            put("description", description.trim())
            put("created_at", System.currentTimeMillis())
        }
        val id = writableDatabase.insert("playlists", null, cv)
        notifyChanged()
        return id
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val cv = ContentValues().apply { put("name", newName.trim()) }
        writableDatabase.update("playlists", cv, "id = ?", arrayOf(playlistId.toString()))
        notifyChanged()
    }

    fun deletePlaylist(playlistId: Long) {
        writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
        notifyChanged()
    }

    fun getPlaylists(): List<Playlist> {
        val list = mutableListOf<Playlist>()
        val sql = """
            SELECT p.id, p.name, p.description, p.created_at,
                   COUNT(pt.track_id) AS track_count,
                   (SELECT t.thumbnail_url
                    FROM playlist_tracks pt2
                    JOIN tracks t ON t.id = pt2.track_id
                    WHERE pt2.playlist_id = p.id
                    ORDER BY pt2.position ASC LIMIT 1) AS cover_url
            FROM playlists p
            LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id
            GROUP BY p.id
            ORDER BY p.created_at DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, emptyArray()).use { c ->
            while (c.moveToNext()) {
                list += Playlist(
                    id = c.getLong(0),
                    name = c.getString(1),
                    description = c.getString(2),
                    createdAt = c.getLong(3),
                    trackCount = c.getInt(4),
                    coverUrl = c.getString(5),
                )
            }
        }
        return list
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        upsertTrack(track)
        val db = writableDatabase
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        val cv = ContentValues().apply {
            put("playlist_id", playlistId)
            put("track_id", track.id)
            put("position", nextPos)
        }
        db.insertWithOnConflict("playlist_tracks", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        notifyChanged()
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND track_id = ?",
            arrayOf(playlistId.toString(), trackId),
        )
        notifyChanged()
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val tracks = getPlaylistTracks(playlistId).toMutableList()
        if (fromIndex !in tracks.indices || toIndex !in tracks.indices || fromIndex == toIndex) return
        val item = tracks.removeAt(fromIndex)
        tracks.add(toIndex, item)
        val db = writableDatabase
        db.beginTransaction()
        try {
            tracks.forEachIndexed { idx, track ->
                val cv = ContentValues().apply { put("position", idx) }
                db.update(
                    "playlist_tracks",
                    cv,
                    "playlist_id = ? AND track_id = ?",
                    arrayOf(playlistId.toString(), track.id),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    fun getPlaylistTracks(playlistId: Long): List<Track> = queryTracks(
        """
        SELECT t.* FROM tracks t
        JOIN playlist_tracks pt ON pt.track_id = t.id
        WHERE pt.playlist_id = ?
        ORDER BY pt.position ASC
        """.trimIndent(),
        arrayOf(playlistId.toString()),
    )

    // --- Lyrics Cache ---

    fun getCachedLyrics(trackId: String): Triple<String, String, String>? {
        readableDatabase.rawQuery(
            "SELECT synced_lrc, plain_lyrics, source FROM lyrics_cache WHERE track_id = ?",
            arrayOf(trackId),
        ).use { c ->
            return if (c.moveToFirst()) Triple(c.getString(0), c.getString(1), c.getString(2)) else null
        }
    }

    fun saveLyrics(trackId: String, syncedLrc: String, plainLyrics: String, source: String) {
        val cv = ContentValues().apply {
            put("track_id", trackId)
            put("synced_lrc", syncedLrc)
            put("plain_lyrics", plainLyrics)
            put("source", source)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("lyrics_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Search History ---

    fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val cv = ContentValues().apply {
            put("query", trimmed)
            put("searched_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    fun getSearchHistory(limit: Int = 10): List<String> {
        val items = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT query FROM search_history ORDER BY searched_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) items += c.getString(0)
        }
        return items
    }

    fun deleteSearchQuery(query: String) {
        writableDatabase.delete("search_history", "query = ?", arrayOf(query))
        notifyChanged()
    }

    // --- Preferences ---

    fun getPolarity(): ThemePolarity {
        readableDatabase.rawQuery(
            "SELECT pref_value FROM prefs WHERE pref_key = 'polarity'",
            emptyArray(),
        ).use { c ->
            if (c.moveToFirst()) {
                return runCatching { ThemePolarity.valueOf(c.getString(0)) }
                    .getOrDefault(ThemePolarity.VOID)
            }
        }
        return ThemePolarity.VOID
    }

    fun setPolarity(polarity: ThemePolarity) {
        val cv = ContentValues().apply {
            put("pref_key", "polarity")
            put("pref_value", polarity.name)
        }
        writableDatabase.insertWithOnConflict("prefs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    companion object {
        private const val DB_NAME = "lowfreq.db"
        private const val DB_VERSION = 3
        private const val MAX_PLAY_EVENTS = 250
    }
}
