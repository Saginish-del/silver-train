package com.netzgram.core.model

/**
 * Runtime configuration for initializing TDLib.
 * Credentials MUST originate from BuildConfig (populated from local.properties) and never be hardcoded.
 */
data class TdLibConfig(
    val apiId: Int,
    val apiHash: String,
    val databaseDirectory: String,
    val filesDirectory: String,
    val deviceModel: String,
    val systemVersion: String,
    val appVersion: String,
    val systemLanguageCode: String = "en",
    val useTestDc: Boolean = false,
) {
    val hasValidCredentials: Boolean
        get() = apiId > 0 && apiHash.isNotBlank() && apiHash != "your_api_hash_here"
}
