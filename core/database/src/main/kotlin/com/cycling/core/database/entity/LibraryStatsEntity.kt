package com.cycling.core.database.entity

data class LibraryStatsEntity(
    val totalSongs: Int,
    val hrCount: Int,
    val sqCount: Int,
    val hqCount: Int,
    val othersCount: Int
)
