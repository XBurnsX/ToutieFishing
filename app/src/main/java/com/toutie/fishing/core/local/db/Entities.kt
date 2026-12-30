package com.toutie.fishing.core.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "logbooks")
data class LogbookEntity(
    @PrimaryKey val id: String,
    val jenisIkan: String?,
    val jumlahIkan: Int?,
    val waktuMillis: Long?,
    val tempatPenangkapan: String?,
    val fotoIkan: String?,
    val beratIkan: Double?,
    val panjangIkan: Double?,
    val umpan: String?,
    val dilepaskan: Boolean?,
    val catatan: String?,
)

@Entity(tableName = "maps")
data class MapEntity(
    @PrimaryKey val id: String,
    val logbookId: String?,
    val placeName: String?,
    val lat: Double?,
    val lon: Double?,
)
