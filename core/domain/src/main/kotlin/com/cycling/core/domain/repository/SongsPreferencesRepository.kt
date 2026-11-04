package com.cycling.core.domain.repository

import com.cycling.core.model.SortOrder
import com.cycling.core.model.ViewMode

interface SongsPreferencesRepository {
    suspend fun getViewMode(): ViewMode
    suspend fun getSortOrder(): SortOrder
    suspend fun getSortAscending(): Boolean
    suspend fun saveViewMode(viewMode: ViewMode)
    suspend fun saveSortOrder(sortOrder: SortOrder)
    suspend fun saveSortAscending(ascending: Boolean)
}
