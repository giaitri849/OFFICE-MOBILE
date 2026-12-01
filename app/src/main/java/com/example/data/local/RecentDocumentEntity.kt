package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.DocumentSource
import com.example.data.model.DocumentType
import com.example.data.model.OfficeDocument

@Entity(tableName = "recent_documents")
data class RecentDocumentEntity(
  @PrimaryKey val id: String,
  val title: String,
  val type: String,
  val source: String,
  val uriOrUrl: String,
  val mimeType: String,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val localOfflinePath: String? = null,
  val driveFileId: String? = null,
  val isSample: Boolean = false,
) {
  fun toModel(): OfficeDocument = OfficeDocument(
    id = id,
    title = title,
    type = DocumentType.fromNameSafe(type),
    source = DocumentSource.fromNameSafe(source),
    uriOrUrl = uriOrUrl,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    lastModifiedMillis = lastModifiedMillis,
    localOfflinePath = localOfflinePath,
    driveFileId = driveFileId,
    isSample = isSample,
  )

  companion object {
    fun fromModel(doc: OfficeDocument): RecentDocumentEntity = RecentDocumentEntity(
      id = doc.id,
      title = doc.title,
      type = doc.type.name,
      source = doc.source.name,
      uriOrUrl = doc.uriOrUrl,
      mimeType = doc.mimeType,
      sizeBytes = doc.sizeBytes,
      lastModifiedMillis = doc.lastModifiedMillis,
      localOfflinePath = doc.localOfflinePath,
      driveFileId = doc.driveFileId,
      isSample = doc.isSample,
    )
  }
}
