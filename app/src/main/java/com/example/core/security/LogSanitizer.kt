package com.example.core.security

/**
 * Redacts sensitive VPN credentials (UUIDs, passwords, REALITY keys, subscription tokens)
 * before emitting diagnostic logs or displaying config previews.
 */
object LogSanitizer {

    private val uuidRegex = Regex(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    )

    private val sensitiveJsonFieldRegex = Regex(
        """("(?:id|password|publicKey|shortId|pass|token)"\s*:\s*")([^"]+)(")"""
    )

    private val uriCredentialRegex = Regex(
        """((?:vless|trojan|socks|http|https)://)([^@\s/]+)(@)"""
    )

    fun sanitizeText(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace(uuidRegex, "••••••••-••••-••••-••••-••••••••••••")
            .replace(sensitiveJsonFieldRegex) { match ->
                "${match.groupValues[1]}••••••••${match.groupValues[3]}"
            }
            .replace(uriCredentialRegex) { match ->
                "${match.groupValues[1]}••••••••${match.groupValues[3]}"
            }
    }

    fun maskUrl(url: String): String {
        val trimmed = url.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd == -1) return "••••••••"
        val hostStart = schemeEnd + 3
        val pathStart = trimmed.indexOf('/', hostStart)
        return if (pathStart == -1) {
            trimmed
        } else {
            val hostPart = trimmed.substring(0, pathStart)
            val tail = trimmed.substring(pathStart)
            if (tail.length <= 10) "$hostPart/••••" else "$hostPart/${tail.take(4)}••••${tail.takeLast(4)}"
        }
    }

    fun maskCredential(secret: String): String {
        if (secret.isBlank()) return "—"
        if (secret.length <= 6) return "••••••"
        return "${secret.take(3)}••••••${secret.takeLast(3)}"
    }
}
