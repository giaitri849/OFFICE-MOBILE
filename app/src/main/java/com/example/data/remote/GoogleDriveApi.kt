package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface GoogleDriveApi {
  @GET("drive/v3/files")
  suspend fun listFiles(
    @Header("Authorization") bearerToken: String,
    @Query("q") query: String = "trashed = false and mimeType != 'application/vnd.google-apps.folder'",
    @Query("fields") fields: String = "nextPageToken, files(id, name, mimeType, size, modifiedTime, webViewLink, iconLink)",
    @Query("orderBy") orderBy: String = "modifiedTime desc",
    @Query("pageSize") pageSize: Int = 100,
    @Query("pageToken") pageToken: String? = null,
    @Query("includeItemsFromAllDrives") includeItemsFromAllDrives: Boolean = true,
    @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
  ): DriveFileListResponse

  @POST("drive/v3/files")
  suspend fun createFile(
    @Header("Authorization") bearerToken: String,
    @Body request: CreateDriveFileRequest,
    @Query("fields") fields: String = "id, name, mimeType, size, modifiedTime, webViewLink, iconLink",
  ): DriveFileDto

  @PATCH("drive/v3/files/{fileId}")
  suspend fun renameFile(
    @Header("Authorization") bearerToken: String,
    @Path("fileId") fileId: String,
    @Body request: UpdateDriveFileRequest,
    @Query("fields") fields: String = "id, name, mimeType, size, modifiedTime, webViewLink, iconLink",
  ): DriveFileDto

  @GET("drive/v3/files/{fileId}")
  suspend fun getFileMetadata(
    @Header("Authorization") bearerToken: String,
    @Path("fileId") fileId: String,
    @Query("fields") fields: String = "id, name, mimeType, size, modifiedTime, webViewLink, iconLink",
    @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
  ): DriveFileDto

  @Streaming
  @GET("drive/v3/files/{fileId}?alt=media")
  suspend fun downloadMedia(
    @Header("Authorization") bearerToken: String,
    @Path("fileId") fileId: String,
    @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
  ): Response<ResponseBody>

  @Streaming
  @GET("drive/v3/files/{fileId}/export")
  suspend fun exportFile(
    @Header("Authorization") bearerToken: String,
    @Path("fileId") fileId: String,
    @Query("mimeType") mimeType: String = "application/pdf",
  ): Response<ResponseBody>

  @GET
  suspend fun getUserInfo(
    @Url url: String = "https://www.googleapis.com/oauth2/v3/userinfo",
    @Header("Authorization") bearerToken: String,
  ): GoogleUserInfoDto

  companion object {
    fun create(): GoogleDriveApi {
      val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

      val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

      return Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleDriveApi::class.java)
    }
  }
}
