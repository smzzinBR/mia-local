package com.mia.hybrid.security

/** Client-side guardrail only. Release enforcement must be decided by the authenticated backend. */
data class VersionPolicy(
    val latestVersionCode: Int,
    val minimumSupportedVersionCode: Int,
    val updateUrl: String
) {
    fun requiresUpdate(installedVersionCode: Int): Boolean = installedVersionCode < minimumSupportedVersionCode
}

sealed interface IntegrityState {
    data object NotChecked : IntegrityState
    data object LocalPackageLooksConsistent : IntegrityState
    data class NeedsServerAttestation(val reason: String) : IntegrityState
}
