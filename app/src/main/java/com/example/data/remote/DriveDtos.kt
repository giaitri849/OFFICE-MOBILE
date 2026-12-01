package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DriveFileListResponse(
  @Json(name = "nextPageToken") val nextPageToken: String? = null,
  @Json(name = "files") val files: List<DriveFileDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DriveFileDto(
  @Json(name = "id") val id: String,
  @Json(name = "name") val name: String,
  @Json(name = "mimeType") val mimeType: String,
  @Json(name = "size") val size: String? = null,
  @Json(name = "modifiedTime") val modifiedTime: String? = null,
  @Json(name = "webViewLink") val webViewLink: String? = null,
  @Json(name = "iconLink") val iconLink: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateDriveFileRequest(
  @Json(name = "name") val name: String,
  @Json(name = "mimeType") val mimeType: String,
)

@JsonClass(generateAdapter = true)
data class UpdateDriveFileRequest(
  @Json(name = "name") val name: String,
)

@JsonClass(generateAdapter = true)
data class GoogleUserInfoDto(
  @Json(name = "sub") val sub: String? = null,
  @Json(name = "email") val email: String? = null,
  @Json(name = "name") val name: String? = null,
  @Json(name = "picture") val picture: String? = null,
)
