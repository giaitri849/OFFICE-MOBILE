package com.example.data.auth

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.example.R
import com.example.data.model.GoogleAccountInfo
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.resume

sealed interface SignInOutcome {
  data class Success(val account: GoogleAccountInfo) : SignInOutcome
  data class AuthorizedWithToken(val accessToken: String) : SignInOutcome
  data class NeedsAuthorizationConsent(val pendingIntent: PendingIntent) : SignInOutcome
  data class LaunchLegacySignIn(val intent: Intent) : SignInOutcome
  data object Cancelled : SignInOutcome
  data class Error(
    val message: String,
    val suggestAddGoogleAccount: Boolean = false,
  ) : SignInOutcome
}

sealed interface DriveAuthOutcome {
  data class Authorized(val accessToken: String) : DriveAuthOutcome
  data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome
  data class Error(val message: String, val statusCode: Int? = null) : DriveAuthOutcome
}

class GoogleAuthManager(private val appContext: Context) {
  companion object {
    private const val TAG = "GoogleAuthManager"
    const val SCOPE_OPENID = "openid"
    const val SCOPE_DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"
    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_SPREADSHEETS = "https://www.googleapis.com/auth/spreadsheets"
    const val SCOPE_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"
    const val SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    private const val REGISTERED_DEBUG_SHA1 = "13:9A:35:F0:CD:1B:6F:50:87:9E:00:B9:B9:87:28:20:ED:54:FD:5B"
    private const val MIN_INTERACTIVE_UI_MS = 300L

    internal fun isLikelyUserDismissal(errorMessage: String?, elapsedMs: Long): Boolean {
      if (elapsedMs < MIN_INTERACTIVE_UI_MS) return false
      val msg = errorMessage?.lowercase().orEmpty()
      if (msg.isBlank()) return true
      val technicalIndicators = listOf(
        "cannot find a matching credential",
        "temporarily blocked",
        "developer",
        "reauth",
        "provider",
        "config",
        "284",
        "16:",
        "[16]",
        "sha",
      )
      if (technicalIndicators.any { msg.contains(it) }) return false
      return msg.contains("activity is cancelled by the user") ||
        msg.contains("canceled by the user") ||
        msg.contains("cancelled by user")
    }
  }

  private val credentialManager = CredentialManager.create(appContext)

  @Volatile
  private var inMemoryAccessToken: String? = null

  fun getCachedAccessToken(): String? = inMemoryAccessToken

  fun clearCachedAccessToken() {
    inMemoryAccessToken = null
  }

  suspend fun trySilentAutoSignIn(activity: Activity): SignInOutcome? {
    val gmsStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
    if (gmsStatus != ConnectionResult.SUCCESS) {
      return null
    }

    findLastSignedInDeviceAccount(activity)?.let { return it }

    val clientId = resolveWebClientId()
    if (clientId.isNotBlank()) {
      val authorizedOption = tryCredentialSignIn(
        activity = activity,
        clientId = clientId,
        mode = CredentialSignInMode.AUTHORIZED_AUTO,
      )
      if (authorizedOption is CredentialStepResult.Success) {
        return authorizedOption.outcome
      }
    }
    return null
  }

  suspend fun signInWithGoogle(activity: Activity): SignInOutcome {
    val gmsStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
    if (gmsStatus != ConnectionResult.SUCCESS) {
      return SignInOutcome.Error(
        message = "Thiết bị chưa có hoặc cần cập nhật Google Play Services (mã $gmsStatus) để đăng nhập Google.",
        suggestAddGoogleAccount = false,
      )
    }

    // Step 0: Reuse already signed-in Play Services account for this app if available
    findLastSignedInDeviceAccount(activity)?.let { return it }

    val clientId = resolveWebClientId()

    // Step 1 (Interactive Button Flow): Single-option GetSignInWithGoogleOption via Credential Manager.
    // Avoid calling GetGoogleIdOption interactively because it can fail on real Android 14+ devices
    // with multiple accounts, disabled One Tap prompts, or Play Services cooldowns.
    if (clientId.isNotBlank()) {
      val tStart = SystemClock.elapsedRealtime()
      val outcome = tryCredentialSignIn(
        activity = activity,
        clientId = clientId,
        mode = CredentialSignInMode.EXPLICIT_BUTTON,
      )
      val elapsedMs = SystemClock.elapsedRealtime() - tStart
      when (outcome) {
        is CredentialStepResult.Success -> return outcome.outcome
        is CredentialStepResult.Cancelled -> {
          Log.w(
            TAG,
            "Credential Manager cancelled after ${elapsedMs}ms: ${outcome.errorMessage}",
          )
          if (isLikelyUserDismissal(outcome.errorMessage, elapsedMs)) {
            return SignInOutcome.Cancelled
          }
          Log.w(
            TAG,
            "Technical or fast Credential Manager cancellation detected; falling back to Identity AuthorizationClient",
          )
        }
        is CredentialStepResult.Failed -> {
          Log.w(TAG, "Credential Manager fell back due to: ${outcome.message}")
        }
      }
    }

    // Step 2 & Step 3: Direct Google Play Services Identity / GoogleSignIn fallback
    return signInWithGoogleFallback(activity)
  }

  suspend fun signInWithGoogleFallback(activity: Activity): SignInOutcome {
    val gmsStatus = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
    if (gmsStatus != ConnectionResult.SUCCESS) {
      return SignInOutcome.Error(
        message = "Thiết bị chưa có hoặc cần cập nhật Google Play Services (mã $gmsStatus) để đăng nhập Google.",
        suggestAddGoogleAccount = false,
      )
    }

    findLastSignedInDeviceAccount(activity)?.let { return it }

    // Tier 2: Basic GoogleSignIn intent fallback (email + profile only, avoids triggering
    // Drive OAuth 403 access_denied consent screen during basic Gmail sign-in).
    return SignInOutcome.LaunchLegacySignIn(buildLegacySignInIntent(activity))
  }

  suspend fun trySilentDriveToken(activity: Activity): String? {
    return when (val outcome = authorizeDriveScopes(activity)) {
      is DriveAuthOutcome.Authorized -> outcome.accessToken
      is DriveAuthOutcome.NeedsResolution,
      is DriveAuthOutcome.Error -> null
    }
  }

  private fun resolveWebClientId(): String {
    val fromRes = runCatching {
      appContext.getString(R.string.default_web_client_id)
    }
      .getOrNull()
      ?.trim()
      ?.takeIf { it.isNotBlank() && it != "tam-thoi-chua-dung" }
    return fromRes ?: BuildConfig.GOOGLE_OAUTH_CLIENT_ID.trim()
  }

  @Suppress("DEPRECATION")
  private fun findLastSignedInDeviceAccount(activity: Activity): SignInOutcome.Success? {
    val account = runCatching {
      com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(activity)
    }.getOrNull() ?: return null
    val email = account.email?.trim().orEmpty()
    if (email.isBlank()) return null
    val displayName = account.displayName?.trim()?.takeIf { it.isNotBlank() } ?: email
    return SignInOutcome.Success(
      GoogleAccountInfo(
        email = email,
        displayName = displayName,
        photoUrl = account.photoUrl?.toString(),
        hasDriveAccess = false,
      )
    )
  }

  private enum class CredentialSignInMode {
    AUTHORIZED_AUTO,
    EXPLICIT_BUTTON,
  }

  private sealed interface CredentialStepResult {
    data class Success(val outcome: SignInOutcome.Success) : CredentialStepResult
    data class Cancelled(val errorMessage: String?) : CredentialStepResult
    data class Failed(val message: String) : CredentialStepResult
  }

  private suspend fun tryCredentialSignIn(
    activity: Activity,
    clientId: String,
    mode: CredentialSignInMode,
  ): CredentialStepResult {
    val option = when (mode) {
      CredentialSignInMode.AUTHORIZED_AUTO -> GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .setNonce(generateSecureRandomNonce())
        .build()

      CredentialSignInMode.EXPLICIT_BUTTON -> GetSignInWithGoogleOption.Builder(serverClientId = clientId)
        .setNonce(generateSecureRandomNonce())
        .build()
    }

    val request = GetCredentialRequest.Builder()
      .addCredentialOption(option)
      .build()

    val activityContext = MutableContextWrapper(activity)

    return try {
      val result = credentialManager.getCredential(request = request, context = activityContext)
      val credential = result.credential
      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
        CredentialStepResult.Success(
          SignInOutcome.Success(
            GoogleAccountInfo(
              email = googleIdCredential.id,
              displayName = googleIdCredential.displayName ?: googleIdCredential.id,
              photoUrl = googleIdCredential.profilePictureUri?.toString(),
              hasDriveAccess = false,
            )
          )
        )
      } else {
        CredentialStepResult.Failed("Không nhận diện được thông tin tài khoản Google.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Google Sign-In cancelled (mode=$mode): ${e.errorMessage}", e)
      CredentialStepResult.Cancelled(e.errorMessage?.toString())
    } catch (e: NoCredentialException) {
      Log.w(TAG, "NoCredentialException (mode=$mode): ${e.errorMessage}")
      CredentialStepResult.Failed("Chưa tìm thấy tài khoản Google khả dụng trên thiết bị.")
    } catch (e: GoogleIdTokenParsingException) {
      Log.e(TAG, "Failed to parse Google ID token", e)
      CredentialStepResult.Failed("Phản hồi đăng nhập Google không hợp lệ.")
    } catch (e: GetCredentialException) {
      Log.w(TAG, "Credential Manager error (${e.type}): ${e.errorMessage}")
      CredentialStepResult.Failed("Không thể đăng nhập bằng Credential Manager (${e.type}).")
    } catch (e: Exception) {
      Log.e(TAG, "Unexpected Credential Manager sign-in error", e)
      CredentialStepResult.Failed("Đăng nhập thất bại: ${e.localizedMessage ?: "Lỗi không xác định"}")
    }
  }

  @Suppress("DEPRECATION")
  fun buildLegacySignInIntent(activity: Activity): Intent {
    val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
      com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
    )
      .requestEmail()
      .requestProfile()
      .build()
    return com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(activity, gso).signInIntent
  }

  @Suppress("DEPRECATION")
  fun parseLegacySignInResult(resultCode: Int, data: Intent?): SignInOutcome {
    if (resultCode == Activity.RESULT_CANCELED && data == null) {
      return SignInOutcome.Cancelled
    }
    return try {
      val task = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(data)
      val account = task.getResult(ApiException::class.java)
      val email = account.email.orEmpty()
      val displayName = account.displayName?.takeIf { it.isNotBlank() } ?: email.ifBlank { "Người dùng Google" }
      if (email.isBlank() && account.displayName.isNullOrBlank()) {
        SignInOutcome.Error(
          message = "Không lấy được thông tin email tài khoản Google. Hãy thêm hoặc chọn một tài khoản Google trên thiết bị.",
          suggestAddGoogleAccount = true,
        )
      } else {
        SignInOutcome.Success(
          GoogleAccountInfo(
            email = email.ifBlank { displayName },
            displayName = displayName,
            photoUrl = account.photoUrl?.toString(),
            hasDriveAccess = false,
          )
        )
      }
    } catch (e: ApiException) {
      val statusCode = e.statusCode
      Log.w(TAG, "Legacy GoogleSignIn failed with status=$statusCode", e)
      when (statusCode) {
        CommonStatusCodes.CANCELED,
        12501 -> SignInOutcome.Cancelled
        CommonStatusCodes.DEVELOPER_ERROR,
        12500 -> SignInOutcome.Error(
          message = buildOAuthConfigMismatchMessage(statusCode),
          suggestAddGoogleAccount = true,
        )
        CommonStatusCodes.NETWORK_ERROR -> SignInOutcome.Error(
          message = "Không có kết nối mạng để xác thực Google. Vui lòng kiểm tra Wi-Fi / 4G và thử lại.",
          suggestAddGoogleAccount = false,
        )
        else -> SignInOutcome.Error(
          message = "Chưa đăng nhập được Google (mã $statusCode). Hãy kiểm tra tài khoản Google trong Cài đặt thiết bị và thử lại.",
          suggestAddGoogleAccount = true,
        )
      }
    } catch (e: Exception) {
      Log.e(TAG, "Legacy GoogleSignIn unexpected error", e)
      SignInOutcome.Error(
        message = "Đăng nhập Google thất bại: ${e.localizedMessage ?: "Vui lòng thử lại"}",
        suggestAddGoogleAccount = true,
      )
    }
  }

  fun buildAddGoogleAccountIntent(): Intent = Intent(Settings.ACTION_ADD_ACCOUNT).apply {
    putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }

  suspend fun authorizeDriveScopes(activity: Activity): DriveAuthOutcome {
    val requestedScopes = listOf(
      Scope(SCOPE_DRIVE_READONLY),
      Scope(SCOPE_DRIVE_FILE),
      Scope(SCOPE_SPREADSHEETS),
      Scope(SCOPE_PROFILE),
      Scope(SCOPE_EMAIL),
    )

    val authRequest = AuthorizationRequest.builder()
      .setRequestedScopes(requestedScopes)
      .build()

    return suspendCancellableCoroutine { continuation ->
      Identity.getAuthorizationClient(activity)
        .authorize(authRequest)
        .addOnSuccessListener { result ->
          if (!continuation.isActive) return@addOnSuccessListener
          if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
            if (pendingIntent != null) {
              continuation.resume(DriveAuthOutcome.NeedsResolution(pendingIntent))
            } else {
              continuation.resume(DriveAuthOutcome.Error("Không thể mở màn hình cấp quyền Google."))
            }
          } else {
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
              inMemoryAccessToken = token
              continuation.resume(DriveAuthOutcome.Authorized(token))
            } else {
              continuation.resume(DriveAuthOutcome.Error("Không nhận được mã truy cập Google."))
            }
          }
        }
        .addOnFailureListener { e ->
          if (!continuation.isActive) return@addOnFailureListener
          val statusCode = (e as? ApiException)?.statusCode
          Log.e(TAG, "AuthorizationClient failure (statusCode=$statusCode)", e)
          val msg = when (statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR, 12500 -> buildOAuthConfigMismatchMessage(statusCode)
            CommonStatusCodes.NETWORK_ERROR -> "Không có kết nối mạng để cấp quyền Google Drive."
            else -> "Không thể kết nối Google Play Services: ${e.localizedMessage ?: "Vui lòng thử lại"}"
          }
          continuation.resume(DriveAuthOutcome.Error(msg, statusCode))
        }
    }
  }

  fun handleAuthorizationIntentResult(
    activity: Activity,
    resultCode: Int,
    data: Intent?,
  ): DriveAuthOutcome {
    if (resultCode == Activity.RESULT_CANCELED && data == null) {
      return DriveAuthOutcome.Error(
        message = "Chưa hoàn tất cấp quyền Google Drive & Sheets. Nếu Google báo Lỗi 403: access_denied, hãy kiểm tra mục Google Auth Platform → Audience của dự án edu-office (thêm Gmail vào Test users hoặc Publish App) và xóa Android OAuth Client trùng SHA-1 ở dự án cũ nếu còn tồn tại.",
        statusCode = CommonStatusCodes.CANCELED,
      )
    }
    return try {
      val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
      val token = result.accessToken
      if (!token.isNullOrBlank()) {
        inMemoryAccessToken = token
        DriveAuthOutcome.Authorized(token)
      } else {
        DriveAuthOutcome.Error("Chưa nhận được quyền truy cập Google Drive & Sheets. Tài khoản Gmail của bạn vẫn đã đăng nhập thành công.")
      }
    } catch (e: ApiException) {
      val code = e.statusCode
      Log.e(TAG, "Authorization intent ApiException status=$code", e)
      val msg = when (code) {
        CommonStatusCodes.CANCELED, 12501 ->
          "Chưa hoàn tất cấp quyền Google Drive & Sheets. Nếu gặp Lỗi 403: access_denied, hãy kiểm tra Audience (Test users / Publish App) trên dự án edu-office."
        CommonStatusCodes.DEVELOPER_ERROR, 12500 -> buildOAuthConfigMismatchMessage(code)
        CommonStatusCodes.NETWORK_ERROR -> "Lỗi kết nối mạng khi xác thực Google Drive & Sheets."
        else -> "Không thể hoàn tất cấp quyền Google Drive & Sheets (mã $code). Hãy kiểm tra cấu hình OAuth của dự án edu-office trên Google Cloud Console."
      }
      DriveAuthOutcome.Error(msg, code)
    } catch (e: Exception) {
      Log.e(TAG, "Failed to parse authorization intent result", e)
      DriveAuthOutcome.Error("Chưa hoàn tất cấp quyền Google Drive & Sheets. Hãy kiểm tra lại kết nối và cấu hình OAuth dự án edu-office.")
    }
  }

  @Suppress("DEPRECATION")
  suspend fun signOut() {
    withContext(NonCancellable) {
      inMemoryAccessToken = null
      runCatching {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      }.onFailure {
        Log.w(TAG, "clearCredentialState failed", it)
      }
      suspendCancellableCoroutine { cont ->
        val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
          com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
        ).build()
        com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(appContext, gso)
          .signOut()
          .addOnCompleteListener {
            if (cont.isActive) cont.resume(Unit)
          }
      }
    }
  }

  private fun buildOAuthConfigMismatchMessage(statusCode: Int): String {
    val runtimeSha1 = getApkSigningSha1()
    return if (!runtimeSha1.isNullOrBlank() && !runtimeSha1.equals(REGISTERED_DEBUG_SHA1, ignoreCase = true)) {
      "Chữ ký APK hiện tại ($runtimeSha1) chưa khớp với Android OAuth SHA-1 ($REGISTERED_DEBUG_SHA1) cho ${appContext.packageName}. Hãy thêm SHA-1 này vào dự án edu-office trên Firebase/Google Cloud."
    } else {
      "Google OAuth từ chối cấu hình ứng dụng (mã $statusCode). Hãy kiểm tra Android OAuth Client (${appContext.packageName} + SHA-1) đã được tạo trong dự án edu-office (và không bị trùng ở dự án cũ gen-lang-client-0221539833), đồng thời kiểm tra danh sách Test users."
    }
  }

  @Suppress("DEPRECATION")
  fun getApkSigningSha1(): String? {
    return runCatching {
      val pm = appContext.packageManager
      val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo
        val cert = signingInfo?.apkContentsSigners?.firstOrNull()
          ?: signingInfo?.signingCertificateHistory?.firstOrNull()
        cert?.toByteArray()
      } else {
        val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
        info.signatures?.firstOrNull()?.toByteArray()
      } ?: return@runCatching null

      val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
      digest.joinToString(":") { byte -> "%02X".format(byte) }
    }.getOrNull()
  }

  private fun generateSecureRandomNonce(byteLength: Int = 32): String {
    val randomBytes = ByteArray(byteLength)
    SecureRandom().nextBytes(randomBytes)
    return Base64.encodeToString(randomBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
  }
}
