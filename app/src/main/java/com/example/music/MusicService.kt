package com.example.music

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import kotlin.OptIn // Import para OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import androidx.core.graphics.createBitmap

// Imports de ExoPlayer (Media3)
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
// Import para la fábrica de renderizadores
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper


@Suppress("OPT_IN_ARGUMENT_IS_NOT_MARKER")
@UnstableApi
@OptIn(UnstableApi::class)
class MusicService : Service() {

    private val binder = MusicBinder()

    // Reemplazar MediaPlayer con ExoPlayer
    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    private var currentSongList: List<Song> = emptyList()
    private var currentSongIndex: Int = -1
    var currentSong: Song? = null

    private var packageName: String = ""

    private val notificationId = 1
    private val channelId = "music_channel_id"
    private lateinit var notificationManager: NotificationManager

    lateinit var fallbackAlbumArt: Bitmap

    companion object {
        const val ACTION_PLAY = "com.example.music.ACTION_PLAY"
        const val ACTION_PAUSE = "com.example.music.ACTION_PAUSE"
        const val ACTION_STOP = "com.example.music.ACTION_STOP"
        const val ACTION_PREVIOUS = "com.example.music.ACTION_PREVIOUS"
        const val ACTION_NEXT = "com.example.music.ACTION_NEXT"
        const val ACTION_WIDGET_UPDATE = "com.example.music.ACTION_WIDGET_UPDATE"
    }


    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        packageName = applicationContext.packageName
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        fallbackAlbumArt = getBitmapFromVectorDrawable(this, R.drawable.ic_play)

        // =============================================
        // INICIO DE LA CORRECCIÓN: Forzar el códec de software
        // =============================================
        // 1. Crear una fábrica de "renderizadores"
        val renderersFactory = DefaultRenderersFactory(this)
            // 2. Cambiar de ON a PREFER
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        // 3. Pasar la fábrica al construir ExoPlayer
        exoPlayer = ExoPlayer.Builder(this, renderersFactory).build().apply {
            // =============================================
            // FIN DE LA CORRECCIÓN
            // =============================================
            addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    super.onMediaItemTransition(mediaItem, reason)
                    currentSongIndex = this@apply.currentMediaItemIndex
                    currentSong = currentSongList.getOrNull(currentSongIndex)
                    currentSong?.let {
                        Log.d("MusicService", "Transición a: ${it.title}")
                        updateNotification()
                        updateAllWidgets()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    super.onIsPlayingChanged(isPlaying)
                    updateNotification()
                    updateAllWidgets()
                }

                override fun onPlayerError(error: PlaybackException) {
                    super.onPlayerError(error)
                    Log.e("MusicService", "ExoPlayer Error: ${error.message}", error)
                    if (exoPlayer?.hasNextMediaItem() == true) {
                        exoPlayer?.seekToNextMediaItem()
                    }
                }
            })
        }

        mediaSession = MediaSession.Builder(this, exoPlayer!!).build()
        createNotificationChannel()
    }


    private fun getBitmapFromVectorDrawable(context: Context, drawableId: Int): Bitmap {
        val drawable = ContextCompat.getDrawable(context, drawableId)
            ?: throw NullPointerException("Drawable not found")

        if (drawable is android.graphics.drawable.BitmapDrawable) {
            return drawable.bitmap
        }

        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 1
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 1

        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }


    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d("MusicService", "onStartCommand, action: $action")

        when (action) {
            ACTION_PLAY -> exoPlayer?.play()
            ACTION_PAUSE -> exoPlayer?.pause()
            ACTION_STOP -> stop()
            ACTION_PREVIOUS -> exoPlayer?.seekToPreviousMediaItem()
            ACTION_NEXT -> exoPlayer?.seekToNextMediaItem()
        }

        return START_NOT_STICKY
    }


    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    // --- Lógica de Notificación y Servicio en Primer Plano ---

    private fun createNotificationChannel() {
        val name = getString(R.string.notification_channel_name)
        val descriptionText = getString(R.string.notification_channel_description)
        val importance = NotificationManager.IMPORTANCE_LOW
        val channel = NotificationChannel(channelId, name, importance).apply {
            description = descriptionText
        }
        notificationManager.createNotificationChannel(channel)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createNotification(song: Song, isPlaying: Boolean): Notification {
        val notificationIntent = Intent(this, PlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val art = getAlbumArt(song.id) ?: fallbackAlbumArt

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setSmallIcon(R.drawable.ic_play)
            .setLargeIcon(art)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setStyle(
                MediaStyleNotificationHelper.MediaStyle(mediaSession!!)
                    .setShowActionsInCompactView(0, 1, 2) // Prev, Play, Next
            )
            .build()
    }

    private fun startForegroundService(song: Song) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                val notification = createNotification(song, true)
                startForeground(notificationId, notification)
            } else {
                Log.w("MusicService", "No se tiene permiso POST_NOTIFICATIONS, no se puede iniciar startForeground.")
            }
        } else {
            val notification = createNotification(song, true)
            startForeground(notificationId, notification)
        }
    }

    private fun updateNotification() {
        currentSong?.let { song ->
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val notification = createNotification(song, exoPlayer?.isPlaying ?: false)
                notificationManager.notify(notificationId, notification)
            }
        }
    }

    fun getAlbumArt(songId: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            val contentUri: Uri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                songId
            )
            retriever.setDataSource(this, contentUri)
            val art = retriever.embeddedPicture
            if (art != null) {
                return BitmapFactory.decodeByteArray(art, 0, art.size)
            }
        } catch (e: Exception) {
            Log.e("MusicService", "Error al obtener carátula: ${e.message}")
        } finally {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    retriever.close()
                } else {
                    @Suppress("DEPRECATION")
                    retriever.release()
                }
            } catch (e: IOException) {
                Log.e("MusicService", "Error al liberar MediaMetadataRetriever: ${e.message}")
            }
        }
        return null
    }


    // --- Lógica del Reproductor ---

    fun setPlaylist(songs: List<Song>, index: Int) {
        this.currentSongList = songs
        this.currentSongIndex = index
        this.currentSong = songs.getOrNull(index)
        Log.d("MusicService", "Playlist establecida. ${songs.size} canciones. Índice actual: $index")

        exoPlayer?.let { player ->
            val mediaItems = songs.map { song ->
                val contentUri: Uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    song.id
                )

                val metadata = MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .build()

                MediaItem.Builder()
                    .setUri(contentUri)
                    .setMediaId(song.id.toString())
                    .setMediaMetadata(metadata)
                    .build()
            }

            player.setMediaItems(mediaItems)
            player.prepare()
            Log.d("MusicService", "ExoPlayer preparado con ${mediaItems.size} canciones.")
        }
    }

    fun play(song: Song) {
        Log.d("MusicService", "Reproduciendo: ${song.title}")

        currentSong = song
        currentSongIndex = currentSongList.indexOfFirst { it.id == song.id }
        if (currentSongIndex == -1) {
            Log.w("MusicService", "La canción ${song.title} no se encontró en la lista. Creando lista de 1.")
            setPlaylist(listOf(song), 0)
        }

        exoPlayer?.let { player ->
            if (player.currentMediaItemIndex != currentSongIndex) {
                player.seekToDefaultPosition(currentSongIndex)
            }
            player.playWhenReady = true // Inicia la reproducción

            startForegroundService(song)
            updateAllWidgets()
        }
    }


    fun pause() {
        exoPlayer?.pause()
        stopForeground(STOP_FOREGROUND_DETACH)
    }

    fun resume() {
        exoPlayer?.play()
        currentSong?.let { startForegroundService(it) }
    }

    fun stop() {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        currentSong = null
        currentSongIndex = -1
        Log.d("MusicService", "Reproducción detenida")

        updateAllWidgets()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    // --- Métodos de utilidad ---

    fun isPlaying(): Boolean {
        return exoPlayer?.isPlaying ?: false
    }

    fun getCurrentPosition(): Int {
        return exoPlayer?.currentPosition?.toInt() ?: 0
    }

    fun getDuration(): Int {
        return exoPlayer?.duration?.toInt() ?: 0
    }

    fun seekTo(position: Int) {
        exoPlayer?.seekTo(position.toLong())
    }

    // --- Lógica del Widget ---

    private fun scaleBitmapForWidget(bitmap: Bitmap): Bitmap {
        val targetSizePx = (128 * resources.displayMetrics.density).toInt()
        if (bitmap.width <= targetSizePx && bitmap.height <= targetSizePx) {
            return bitmap
        }
        val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val finalWidth: Int
        val finalHeight: Int
        if (ratio > 1) {
            finalWidth = targetSizePx
            finalHeight = (targetSizePx / ratio).toInt()
        } else {
            finalHeight = targetSizePx
            finalWidth = (targetSizePx * ratio).toInt()
        }
        return Bitmap.createScaledBitmap(bitmap, finalWidth, finalHeight, true)
    }

    fun updateAllWidgets() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, MusicWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)

        if (appWidgetIds.isEmpty()) {
            return
        }

        val intent = Intent(this, MusicWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds)
            putExtra("song_title", currentSong?.title ?: getString(R.string.widget_song_title_default))
            putExtra("song_artist", currentSong?.artist ?: getString(R.string.artist_unknown))
            putExtra("is_playing", isPlaying())

            val originalArt = currentSong?.id?.let { getAlbumArt(it) } ?: fallbackAlbumArt
            val thumbnail = scaleBitmapForWidget(originalArt)
            putExtra("album_art", thumbnail)
        }
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        stop()
        mediaSession?.release()
        exoPlayer?.release()
        exoPlayer = null
        mediaSession = null
        Log.d("MusicService", "Servicio destruido")
    }

    inner class MusicBinder : Binder() {
        fun getService(): MusicService {
            return this@MusicService
        }
    }
}