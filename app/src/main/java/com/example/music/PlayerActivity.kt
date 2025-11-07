package com.example.music

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.Button
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PlayerActivity : AppCompatActivity() {

    private lateinit var musicService: MusicService
    private var isBound = false

    // Variables para la lista y el índice
    private var song: Song? = null
    private var songList: ArrayList<Song>? = null
    private var songIndex: Int = -1


    // Vistas
    private lateinit var titleTextView: TextView
    private lateinit var artistTextView: TextView
    private lateinit var playButton: Button
    private lateinit var pauseButton: Button
    private lateinit var stopButton: Button
    private lateinit var seekBar: SeekBar
    private lateinit var albumArtImageView: ImageView

    // Hilo para actualizar la SeekBar
    private var seekBarUpdateThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        // Inicializar vistas
        titleTextView = findViewById(R.id.song_title)
        artistTextView = findViewById(R.id.song_artist)
        playButton = findViewById(R.id.btn_play)
        pauseButton = findViewById(R.id.btn_pause)
        stopButton = findViewById(R.id.btn_stop)
        seekBar = findViewById(R.id.seek_bar)
        albumArtImageView = findViewById(R.id.album_art_imageview)


        // Obtener la canción del intent
        song = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra("song", Song::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra("song") // Tipo <Song> inferido
        }

        // Obtener la lista y el índice
        songList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra("song_list", Song::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra("song_list")
        }
        songIndex = intent.getIntExtra("song_index", -1)


        // Si no hay canción (raro), cerramos la activity
        if (song == null || songList == null || songIndex == -1) {
            Log.e("PlayerActivity", "Datos de la canción incompletos (song, list o index nulos), cerrando PlayerActivity.")
            finish()
            return
        }

        // Mostrar información de la canción
        song?.let {
            titleTextView.text = it.title
            artistTextView.text = it.artist
        }

        // Configurar botones
        playButton.setOnClickListener {
            if (isBound) {
                musicService.resume()
                updatePlaybackState()
            }
        }

        pauseButton.setOnClickListener {
            if (isBound) {
                musicService.pause()
                updatePlaybackState()
            }
        }

        stopButton.setOnClickListener {
            if (isBound) {
                musicService.stop()
                updatePlaybackState()
            }
        }

        // Configurar seek bar
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && isBound) {
                    musicService.seekTo(progress)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Conectar al servicio de música
        val intent = Intent(this, MusicService::class.java)
        startService(intent)
        bindService(intent, connection, BIND_AUTO_CREATE)
    }

    /**
     * Actualiza el estado de los botones Play/Pause.
     */
    private fun updatePlaybackState() {
        if (!isBound) return

        try {
            val isPlaying = musicService.isPlaying()
            playButton.isEnabled = !isPlaying
            pauseButton.isEnabled = isPlaying
            stopButton.isEnabled = true
        } catch (e: Exception) {
            Log.e("PlayerActivity", "Error actualizando estado: ${e.message}")
        }
    }

    /**
     * Inicia un hilo para actualizar la SeekBar
     */
    private fun startSeekBarUpdates() {
        // Detener hilo anterior si existe
        stopSeekBarUpdates()

        seekBarUpdateThread = Thread {
            while (isBound) {
                try {
                    Thread.sleep(1000) // Actualizar cada segundo

                    runOnUiThread {
                        if (isBound) {
                            try {
                                val duration = musicService.getDuration()
                                val currentPosition = musicService.getCurrentPosition()

                                if (duration > 0) {
                                    seekBar.max = duration
                                    seekBar.progress = currentPosition
                                }
                            } catch (_: IllegalStateException) {
                                Log.w("PlayerActivity", "MediaPlayer no estaba listo para getDuration/Position.")
                            }
                        }
                    }
                } catch (_: InterruptedException) {
                    Log.d("PlayerActivity", "Hilo de SeekBar interrumpido.")
                    break
                }
            }
            Log.d("PlayerActivity", "Hilo de SeekBar detenido.")
        }
        seekBarUpdateThread?.start()
    }

    private fun stopSeekBarUpdates() {
        seekBarUpdateThread?.interrupt()
        seekBarUpdateThread = null
    }

    /**
     * Objeto de conexión para el Service
     */
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as MusicService.MusicBinder
            musicService = binder.getService()
            isBound = true

            Log.d("PlayerActivity", "Servicio conectado")

            song?.let { songFromIntent ->

                // Enviar la lista y el índice al servicio
                songList?.let {
                    musicService.setPlaylist(it, songIndex)
                }

                // Cargar carátula (o el fallback)
                // ESTA LÍNEA AHORA FUNCIONARÁ
                val art = musicService.getAlbumArt(songFromIntent.id)
                if (art != null) {
                    albumArtImageView.setImageBitmap(art)
                } else {
                    albumArtImageView.setImageBitmap(musicService.fallbackAlbumArt)
                }

                // Comprobar si debemos iniciar la reproducción
                if (!musicService.isPlaying() || musicService.currentSong?.id != songFromIntent.id) {
                    Log.d("PlayerActivity", "Iniciando reproducción de nueva canción.")
                    musicService.play(songFromIntent)
                } else {
                    Log.d("PlayerActivity", "La canción ya se estaba reproduciendo. Sincronizando UI.")
                    // Sincronizar la UI con la info del servicio
                    titleTextView.text = musicService.currentSong?.title
                    artistTextView.text = musicService.currentSong?.artist
                }

                updatePlaybackState()
                startSeekBarUpdates()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.d("PlayerActivity", "Servicio desconectado")
            isBound = false
            stopSeekBarUpdates()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d("PlayerActivity", "onDestroy")

        if (isBound) {
            if (musicService.isPlaying()) {
                // ESTA LÍNEA AHORA FUNCIONARÁ
                musicService.updateAllWidgets()
            }
            stopSeekBarUpdates() // Detener el hilo
            unbindService(connection)
            isBound = false
        }
    }
}