package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentDocumentDao {
  @Query("SELECT * FROM recent_documents WHERE isSample = 0 ORDER BY lastModifiedMillis DESC")
  fun observeRecentDocuments(): Flow<List<RecentDocumentEntity>>

  @Query("SELECT * FROM recent_documents WHERE isSample = 1 ORDER BY id ASC")
  fun observeSampleDocuments(): Flow<List<RecentDocumentEntity>>

  @Query("SELECT * FROM recent_documents WHERE id = :id LIMIT 1")
  suspend fun getDocumentById(id: String): RecentDocumentEntity?

  @Query("SELECT * FROM recent_documents WHERE isSample = 0 AND (source = 'LOCAL' OR localOfflinePath IS NOT NULL) ORDER BY lastModifiedMillis DESC")
  fun observeDeviceAndOfflineDocuments(): Flow<List<RecentDocumentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDocument(document: RecentDocumentEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertIfAbsent(documents: List<RecentDocumentEntity>)

  @Query("DELETE FROM recent_documents WHERE isSample = 1 AND id NOT IN (:activeIds)")
  suspend fun deleteOldSamplesNotIn(activeIds: List<String>)

  @Query("UPDATE recent_documents SET title = :newTitle WHERE id = :id")
  suspend fun renameDocument(id: String, newTitle: String)

  @Query("UPDATE recent_documents SET localOfflinePath = :path, sizeBytes = :sizeBytes WHERE id = :id")
  suspend fun updateOfflinePath(id: String, path: String?, sizeBytes: Long)

  @Query("DELETE FROM recent_documents WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("DELETE FROM recent_documents WHERE isSample = 1 OR id LIKE 'sample_%' OR id LIKE 'recent_sample_%'")
  suspend fun deleteAllSamples()

  @Query("UPDATE recent_documents SET localOfflinePath = NULL WHERE isSample = 0")
  suspend fun clearAllOfflinePaths()
}
