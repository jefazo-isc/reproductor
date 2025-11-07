package com.example.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var songAdapter: SongAdapter

    // CAMBIO: Almacenamos la lista de canciones para pasarla
    private var songList: List<Song> = emptyList()

    // Variables para controlar el estado de permisos
    private var readAudioPermissionGranted = false
    private var postNotificationsPermissionGranted = false

    // Se usa RequestMultiplePermissions para pedir ambos permisos a la vez.
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->

        // Comprobar permiso de audio
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        readAudioPermissionGranted = permissions[audioPermission] ?: false

        // Comprobar permiso de notificaciones (solo si es Android 13+)
        postNotificationsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.POST_NOTIFICATIONS] ?: false
        } else {
            // En versiones anteriores a 13, el permiso se da por defecto
            true
        }

        // Cargar canciones solo si tenemos permiso de audio
        if (readAudioPermissionGranted) {
            Log.d("MainActivity", "Permiso de audio concedido, cargando canciones...")
            loadSongs()
        } else {
            Log.d("MainActivity", "Permiso de audio denegado por el usuario")
            if (!isFinishing) {
                Toast.makeText(
                    this,
                    "Permiso de audio denegado. Mostrando canciones de ejemplo.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            loadSampleSongs()
        }

        if (!postNotificationsPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Log.d("MainActivity", "Permiso de notificación denegado.")
            if (!isFinishing) {
                Toast.makeText(
                    this,
                    "Permiso de notificación denegado. No se mostrarán notificaciones.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recyclerView = findViewById(R.id.recycler_view)
        recyclerView.layoutManager = LinearLayoutManager(this)

        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        // --- Comprobar Permiso de Audio ---
        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        readAudioPermissionGranted = ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

        // --- Comprobar Permiso de Notificaciones ---
        postNotificationsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true // Concedido automáticamente en < 13
        }

        // --- Crear lista de permisos a solicitar ---
        val permissionsToRequest = mutableListOf<String>()
        if (!readAudioPermissionGranted) {
            permissionsToRequest.add(audioPermission)
        }
        if (!postNotificationsPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        // --- Solicitar permisos o cargar canciones ---
        if (permissionsToRequest.isNotEmpty()) {
            Log.d("MainActivity", "Solicitando permisos: $permissionsToRequest")
            requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            // Si ya tenemos todos los permisos, cargar canciones
            Log.d("MainActivity", "Permisos ya concedidos, cargando canciones...")
            loadSongs()
        }
    }

    private fun loadSongs() {
        val songs = mutableListOf<Song>()

        val projection = arrayOf(
            // CAMBIO: Pedir el ID de la canción
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        val cursor: Cursor? = contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )

        cursor?.use {
            // CAMBIO: Obtener la columna del ID
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val pathColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val durationColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)

            var songCount = 0
            while (it.moveToNext()) {
                // CAMBIO: Leer el ID
                val id = it.getLong(idColumn)
                val title = it.getString(titleColumn)
                val artist = it.getString(artistColumn) ?: "Artista Desconocido"
                val path = it.getString(pathColumn) ?: ""
                val duration = it.getLong(durationColumn)
                val album = it.getString(albumColumn) ?: ""

                // Solo agregar si tiene título y path válido
                if (!title.isNullOrEmpty() && path.isNotEmpty()) {
                    // CAMBIO: Pasar el ID al constructor de Song
                    songs.add(Song(id, title, artist, path, duration, album))
                    songCount++
                }
            }

            Log.d("MainActivity", "Canciones encontradas: $songCount")

            if (songCount == 0) {
                Log.d("MainActivity", "No se encontraron canciones, cargando ejemplos")
                loadSampleSongs()
            } else {
                // CAMBIO: Guardar la lista cargada
                this.songList = songs
                setupSongAdapter(songs)
                if (!isFinishing) {
                    Toast.makeText(
                        this,
                        "Se cargaron $songCount canciones",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } ?: run {
            Log.e("MainActivity", "Cursor es nulo, no se pudieron cargar canciones")
            loadSampleSongs()
        }
    }

    private fun loadSampleSongs() {
        // Lista de ejemplo si no hay canciones o permiso denegado
        val sampleSongs = listOf(
            // CAMBIO: Usar 0L como ID para las canciones de ejemplo
            Song(0L, "Canción de ejemplo 1", "Artista 1", "", 0, ""),
            Song(0L, "Canción de ejemplo 2", "Artista 2", "", 0, ""),
            Song(0L, "Canción de ejemplo 3", "Artista 3", "", 0, "")
        )
        // CAMBIO: Guardar la lista de ejemplo
        this.songList = sampleSongs
        setupSongAdapter(sampleSongs)
    }

    private fun setupSongAdapter(songs: List<Song>) {
        // CAMBIO: El lambda ahora recibe 'position' (un Int)
        songAdapter = SongAdapter(songs) { position ->
            val song = songs[position]
            Log.d("MainActivity", "Canción seleccionada: ${song.title}")

            val intent = Intent(this, PlayerActivity::class.java).apply {
                // CAMBIO: Pasamos la lista completa y el índice
                // Song ya implementa Parcelable, así que ArrayList<Song> funciona.
                putParcelableArrayListExtra("song_list", ArrayList(songs))
                putExtra("song_index", position)

                // Mantenemos esto por conveniencia para PlayerActivity
                putExtra("song", song)
            }
            startActivity(intent)
        }
        recyclerView.adapter = songAdapter
    }
}