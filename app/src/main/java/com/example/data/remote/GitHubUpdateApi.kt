package com.example.data.remote

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Keep
@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
  @Json(name = "id") val id: Long = 0L,
  @Json(name = "tag_name") val tagName: String = "",
  @Json(name = "name") val name: String? = null,
  @Json(name = "body") val body: String? = null,
  @Json(name = "html_url") val htmlUrl: String = "",
  @Json(name = "draft") val draft: Boolean = false,
  @Json(name = "prerelease") val prerelease: Boolean = false,
  @Json(name = "published_at") val publishedAt: String? = null,
  @Json(name = "assets") val assets: List<GitHubAssetDto> = emptyList(),
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
  @Json(name = "id") val id: Long = 0L,
  @Json(name = "name") val name: String = "",
  @Json(name = "size") val size: Long = 0L,
  @Json(name = "browser_download_url") val browserDownloadUrl: String = "",
  @Json(name = "content_type") val contentType: String? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunsResponse(
  @Json(name = "total_count") val totalCount: Int = 0,
  @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList(),
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
  @Json(name = "id") val id: Long = 0L,
  @Json(name = "run_number") val runNumber: Int = 0,
  @Json(name = "name") val name: String? = null,
  @Json(name = "display_title") val displayTitle: String? = null,
  @Json(name = "status") val status: String? = null,
  @Json(name = "conclusion") val conclusion: String? = null,
  @Json(name = "html_url") val htmlUrl: String = "",
  @Json(name = "updated_at") val updatedAt: String? = null,
  @Json(name = "head_commit") val headCommit: GitHubHeadCommitDto? = null,
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubHeadCommitDto(
  @Json(name = "message") val message: String? = null,
)

@Keep
interface GitHubUpdateApi {
  @GET("repos/{owner}/{repo}/releases/latest")
  suspend fun getLatestRelease(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
    @Header("Accept") accept: String = "application/vnd.github+json",
    @Header("User-Agent") userAgent: String = "EduOffice-Android",
  ): Response<GitHubReleaseDto>

  @GET("repos/{owner}/{repo}/releases")
  suspend fun listReleases(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
    @Query("per_page") perPage: Int = 10,
    @Header("Accept") accept: String = "application/vnd.github+json",
    @Header("User-Agent") userAgent: String = "EduOffice-Android",
  ): Response<List<GitHubReleaseDto>>

  @GET("repos/{owner}/{repo}/actions/workflows/{workflowId}/runs")
  suspend fun listWorkflowRuns(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
    @Path("workflowId") workflowId: String,
    @Query("status") status: String = "success",
    @Query("per_page") perPage: Int = 5,
    @Header("Accept") accept: String = "application/vnd.github+json",
    @Header("User-Agent") userAgent: String = "EduOffice-Android",
  ): Response<GitHubWorkflowRunsResponse>

  companion object {
    fun createOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

    fun create(client: OkHttpClient = createOkHttpClient()): GitHubUpdateApi {
      val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

      return Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubUpdateApi::class.java)
    }
  }
}
