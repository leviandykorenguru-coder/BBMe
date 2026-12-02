package com.example.bbme

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

internal object AppIntegrity {
    fun isOfficialBuild(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        val expected = BuildConfig.EXPECTED_SIGNING_CERT_SHA256.lowercase()
        if (expected.length != 64) return false
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            val certificates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signing = info.signingInfo ?: return@runCatching false
                if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            }
            certificates.orEmpty().any { certificate ->
                MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte) } == expected
            }
        }.getOrDefault(false)
    }
}
