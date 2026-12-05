package com.violinsheet.feature.annotation.text

private const val NO_SCHEME = "Start with http:// or https://"
private const val NO_HOST = "Not a web address"
private const val SEPARATOR = "://"

private fun schemeOf(url: String): String? {
    val at = url.indexOf(SEPARATOR)
    if (at < 0) return null
    return url.substring(0, at).lowercase().takeIf { it == "http" || it == "https" }
}

private fun authorityOf(url: String): String =
    url.substringAfter(SEPARATOR).substringBefore('/').substringBefore('?').substringBefore('#')

private fun hostOf(url: String): String = authorityOf(url).substringAfterLast('@').substringBefore(':')

private fun validPort(authority: String): Boolean {
    val host = authority.substringAfterLast('@')
    if (!host.contains(':')) return true
    val port = host.substringAfter(':')
    return port.isEmpty() || port.all { it in '0'..'9' }
}

internal fun linkError(input: String): String? {
    val url = input.trim()
    if (url.isEmpty()) return null
    if (schemeOf(url) == null) return NO_SCHEME
    if (url.any { it.isWhitespace() }) return NO_HOST
    val host = hostOf(url)
    val validHost = host.isNotEmpty() && host.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '.' }
    return if (validHost && validPort(authorityOf(url))) null else NO_HOST
}

internal fun normalisedLink(input: String): String {
    val url = input.trim()
    val at = url.indexOf(SEPARATOR)
    return if (at < 0) url else url.substring(0, at).lowercase() + url.substring(at)
}

internal fun linkSite(url: String): String = hostOf(url.trim()).lowercase().removePrefix("www.")
