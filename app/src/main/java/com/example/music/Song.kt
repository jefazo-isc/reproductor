package com.example.music

import android.os.Parcel
import android.os.Parcelable

data class Song(
    // CAMBIO: Se añade el ID, que es necesario para
    // construir una Content URI reproducible.
    val id: Long,
    val title: String,
    val artist: String,
    val path: String = "", // Mantenemos path por si lo usas en el futuro
    val duration: Long = 0,
    val album: String = ""
) : Parcelable {
    constructor(parcel: Parcel) : this(
        // CAMBIO: Leer el ID
        parcel.readLong(),
        parcel.readString() ?: "",
        parcel.readString() ?: "",
        parcel.readString() ?: "",
        parcel.readLong(),
        parcel.readString() ?: ""
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        // CAMBIO: Escribir el ID
        parcel.writeLong(id)
        parcel.writeString(title)
        parcel.writeString(artist)
        parcel.writeString(path)
        parcel.writeLong(duration)
        parcel.writeString(album)
    }

    override fun describeContents(): Int {
        return 0
    }

    companion object CREATOR : Parcelable.Creator<Song> {
        override fun createFromParcel(parcel: Parcel): Song {
            return Song(parcel)
        }

        override fun newArray(size: Int): Array<Song?> {
            return arrayOfNulls(size)
        }
    }
}