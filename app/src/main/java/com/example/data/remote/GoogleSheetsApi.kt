package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class SpreadsheetMetadataResponse(
  @Json(name = "spreadsheetId") val spreadsheetId: String? = null,
  @Json(name = "properties") val properties: SpreadsheetPropertiesDto? = null,
  @Json(name = "sheets") val sheets: List<SheetMetaDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SpreadsheetPropertiesDto(
  @Json(name = "title") val title: String? = null,
)

@JsonClass(generateAdapter = true)
data class SheetMetaDto(
  @Json(name = "properties") val properties: SheetPropertiesDto? = null,
)

@JsonClass(generateAdapter = true)
data class SheetPropertiesDto(
  @Json(name = "sheetId") val sheetId: Int? = null,
  @Json(name = "title") val title: String? = null,
)

@JsonClass(generateAdapter = true)
data class BatchGetValuesResponse(
  @Json(name = "spreadsheetId") val spreadsheetId: String? = null,
  @Json(name = "valueRanges") val valueRanges: List<ValueRangeDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ValueRangeDto(
  @Json(name = "range") val range: String? = null,
  @Json(name = "majorDimension") val majorDimension: String? = null,
  @Json(name = "values") val values: List<List<String>>? = null,
)

@JsonClass(generateAdapter = true)
data class BatchUpdateValuesRequest(
  @Json(name = "valueInputOption") val valueInputOption: String = "USER_ENTERED",
  @Json(name = "data") val data: List<ValueRangeDto>,
)

@JsonClass(generateAdapter = true)
data class BatchUpdateValuesResponse(
  @Json(name = "spreadsheetId") val spreadsheetId: String? = null,
  @Json(name = "totalUpdatedCells") val totalUpdatedCells: Int? = null,
)

interface GoogleSheetsApi {
  @GET("v4/spreadsheets/{spreadsheetId}")
  suspend fun getSpreadsheetMetadata(
    @Header("Authorization") bearerToken: String,
    @Path("spreadsheetId") spreadsheetId: String,
    @Query("includeGridData") includeGridData: Boolean = false,
    @Query("fields") fields: String = "spreadsheetId,properties.title,sheets(properties(sheetId,title))",
  ): SpreadsheetMetadataResponse

  @GET("v4/spreadsheets/{spreadsheetId}/values:batchGet")
  suspend fun batchGetValues(
    @Header("Authorization") bearerToken: String,
    @Path("spreadsheetId") spreadsheetId: String,
    @Query("ranges") ranges: List<String>,
    @Query("valueRenderOption") valueRenderOption: String = "FORMULA",
  ): BatchGetValuesResponse

  @POST("v4/spreadsheets/{spreadsheetId}/values:batchUpdate")
  suspend fun batchUpdateValues(
    @Header("Authorization") bearerToken: String,
    @Path("spreadsheetId") spreadsheetId: String,
    @Body request: BatchUpdateValuesRequest,
  ): BatchUpdateValuesResponse

  companion object {
    fun create(): GoogleSheetsApi {
      val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

      val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

      return Retrofit.Builder()
        .baseUrl("https://sheets.googleapis.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleSheetsApi::class.java)
    }
  }
}
