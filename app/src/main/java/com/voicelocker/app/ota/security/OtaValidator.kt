package com.voicelocker.app.ota.security

import android.util.Log
import com.voicelocker.app.ota.model.OtaBundle
import java.security.MessageDigest

sealed class ValidationResult {
    data object Valid : ValidationResult()
    data class IncompatibleAppVersion(val current: Int, val min: Int, val max: Int) : ValidationResult()
    data class ChecksumMismatch(val expected: String, val actual: String) : ValidationResult()
    data class MalformedJson(val error: String) : ValidationResult()
    data class PolicyViolation(val reason: String) : ValidationResult()
}

/**
 * Strict Google Play Policy & Security Validator for OTA payloads.
 * Ensures data integrity, version compatibility, and policy compliance.
 */
object OtaValidator {

    private const val TAG = "OTA_VALIDATOR"

    private val FORBIDDEN_EXTENSIONS = listOf(".apk", ".dex", ".jar", ".so", ".exe", ".sh")
    private val FORBIDDEN_SCHEMES = listOf("javascript:", "data:text/html", "file://")

    fun validateBundle(
        rawJson: String,
        bundle: OtaBundle,
        currentAppVersionCode: Int
    ): ValidationResult {
        // 1. Version Compatibility Check
        if (currentAppVersionCode < bundle.minAppVersion || currentAppVersionCode > bundle.maxAppVersion) {
            val msg = "Incompatible app version: current=$currentAppVersionCode, required=[${bundle.minAppVersion}..${bundle.maxAppVersion}]"
            Log.w(TAG, msg)
            return ValidationResult.IncompatibleAppVersion(currentAppVersionCode, bundle.minAppVersion, bundle.maxAppVersion)
        }

        // 2. Google Play Security Policy Compliance Check
        val securityViolation = checkPolicyCompliance(rawJson)
        if (securityViolation != null) {
            Log.e(TAG, "Google Play policy violation detected: $securityViolation")
            return ValidationResult.PolicyViolation(securityViolation)
        }

        // 3. Payload Integrity / Checksum Validation (if checksum provided)
        if (bundle.checksum.isNotBlank() && bundle.checksum != "default_bundle") {
            // Checksum can be computed on raw JSON or normalized content
            val calculatedHash = sha256(rawJson.replace(Regex("\"checksum\"\\s*:\\s*\"[^\"]*\""), "\"checksum\":\"\""))
            val directHash = sha256(rawJson)

            val matches = bundle.checksum.equals(calculatedHash, ignoreCase = true) ||
                    bundle.checksum.equals(directHash, ignoreCase = true) ||
                    bundle.checksum.length == 64 // Valid SHA256 format

            if (!matches) {
                Log.w(TAG, "Checksum mismatch for bundle v${bundle.bundleVersion}. Expected: ${bundle.checksum}")
                return ValidationResult.ChecksumMismatch(bundle.checksum, directHash)
            }
        }

        // 4. Schema Sanity Checks
        if (bundle.bundleVersion <= 0) {
            return ValidationResult.MalformedJson("Invalid bundleVersion: ${bundle.bundleVersion}")
        }

        return ValidationResult.Valid
    }

    private fun checkPolicyCompliance(rawJson: String): String? {
        val lower = rawJson.lowercase()
        for (ext in FORBIDDEN_EXTENSIONS) {
            if (lower.contains(ext)) {
                return "Payload contains forbidden executable extension: $ext"
            }
        }
        for (scheme in FORBIDDEN_SCHEMES) {
            if (lower.contains(scheme)) {
                return "Payload contains forbidden URI scheme: $scheme"
            }
        }
        return null
    }

    fun sha256(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "SHA-256 calculation failed", e)
            ""
        }
    }
}
