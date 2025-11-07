package com.example.music

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView


// CAMBIO: El lambda ahora pasa la 'position' (un Int)
class SongAdapter(private val songs: List<Song>, private val onItemClick: (Int) -> Unit) :
    RecyclerView.Adapter<SongAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return ViewHolder(view)
    }

    @SuppressLint("DefaultLocale", "SetTextI18n")
    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val song = songs[position]
        holder.titleTextView.text = song.title
        holder.artistTextView.text = song.artist

        // Mostrar álbum si está disponible
        if (song.album.isNotEmpty()) {
            holder.albumTextView.text = "Álbum: ${song.album}"
            holder.albumTextView.visibility = View.VISIBLE
        } else {
            holder.albumTextView.visibility = View.GONE
        }

        // Mostrar duración si está disponible
        if (song.duration > 0) {
            val minutes = (song.duration / 1000) / 60
            val seconds = (song.duration / 1000) % 60
            holder.durationTextView.text = String.format("%02d:%02d", minutes, seconds)
            holder.durationTextView.visibility = View.VISIBLE
        } else {
            holder.durationTextView.visibility = View.GONE
        }

        // CAMBIO: Pasar la 'position' en el click
        holder.itemView.setOnClickListener { onItemClick(position) }
    }

    override fun getItemCount(): Int = songs.size

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val titleTextView: TextView = itemView.findViewById(R.id.title_text_view)
        val artistTextView: TextView = itemView.findViewById(R.id.artist_text_view)
        val albumTextView: TextView = itemView.findViewById(R.id.album_text_view)
        val durationTextView: TextView = itemView.findViewById(R.id.duration_text_view)
    }
}