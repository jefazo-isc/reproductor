package com.example.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.widget.RemoteViews

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            Log.d("MusicWidgetProvider", "onUpdate para widget ID: $appWidgetId")

            // =============================================
            // INICIO DE LA CORRECCIÓN: Usar el layout correcto
            // =============================================
            val views = RemoteViews(context.packageName, R.layout.music_widget)
            // =============================================
            // FIN DE LA CORRECCIÓN
            // =============================================

            // Configurar el click para el botón Play/Pause
            views.setOnClickPendingIntent(
                R.id.widget_play_pause,
                getPendingIntent(context, MusicService.ACTION_PLAY)
            )

            // Configurar el click para el botón Stop
            views.setOnClickPendingIntent(
                R.id.widget_stop,
                getPendingIntent(context, MusicService.ACTION_STOP)
            )

            // Establecer el estado inicial (antes de que suene nada)
            views.setTextViewText(R.id.widget_song_title, context.getString(R.string.widget_song_title_default))

            // CAMBIO: Usar el ID que es más probable que sea correcto
            // AHORA ESTE ID EXISTE GRACIAS AL XML CORREGIDO
            views.setTextViewText(R.id.widget_song_artist, context.getString(R.string.widget_artist_default))

            views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_music_note)
            views.setImageViewResource(R.id.widget_play_pause, R.drawable.ic_play)

            // Aplicar los cambios al widget
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        if (intent.action == MusicService.ACTION_WIDGET_UPDATE) {
            Log.d("MusicWidgetProvider", "Recibida acción ACTION_WIDGET_UPDATE")
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val appWidgetIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)

            if (appWidgetIds != null) {
                // Extraer la información de la canción del Intent
                val title = intent.getStringExtra("song_title")
                val artist = intent.getStringExtra("song_artist")
                val isPlaying = intent.getBooleanExtra("is_playing", false)

                val albumArt: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra("album_art", Bitmap::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra("album_art")
                }

                // Actualizar todos los widgets activos
                for (appWidgetId in appWidgetIds) {
                    // =============================================
                    // INICIO DE LA CORRECCIÓN: Usar el layout correcto
                    // =============================================
                    val views = RemoteViews(context.packageName, R.layout.music_widget)
                    // =============================================
                    // FIN DE LA CORRECCIÓN
                    // =============================================

                    views.setTextViewText(R.id.widget_song_title, title)

                    // ======================================================
                    // INICIO DE LA CORRECCIÓN DE BUG
                    // Volvemos a R.id.widget_song_artist. Esto debería funcionar
                    // ahora que el otro error en MusicService.kt está arreglado.
                    // (Y ahora este ID existe en el XML)
                    views.setTextViewText(R.id.widget_song_artist, artist)
                    // FIN DE LA CORRECCIÓN DE BUG
                    // ======================================================

                    if (albumArt != null) {
                        views.setImageViewBitmap(R.id.widget_album_art, albumArt)
                    } else {
                        views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_music_note)
                    }

                    // Actualizar el ícono y la acción del botón Play/Pause
                    if (isPlaying) {
                        views.setImageViewResource(R.id.widget_play_pause, R.drawable.ic_pause)
                        views.setOnClickPendingIntent(
                            R.id.widget_play_pause,
                            getPendingIntent(context, MusicService.ACTION_PAUSE)
                        )
                    } else {
                        views.setImageViewResource(R.id.widget_play_pause, R.drawable.ic_play)
                        views.setOnClickPendingIntent(
                            R.id.widget_play_pause,
                            getPendingIntent(context, MusicService.ACTION_PLAY)
                        )
                    }

                    // Aplicar todas las actualizaciones al widget
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            }
        }
    }

    /**
     * Helper para crear un PendingIntent que llame a una acción en el MusicService.
     */
    private fun getPendingIntent(context: Context, action: String): PendingIntent {
        val intent = Intent(context, MusicService::class.java).apply {
            this.action = action
        }

        // Usar FLAG_IMMUTABLE porque este Intent no cambia
        // Usar getService() porque estamos enviando un comando a un Service
        return PendingIntent.getService(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}