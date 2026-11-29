package com.luna.hifi

/**
 * Conservative allow-list for licences that permit reuse without NC or ND restrictions.
 * The catalogues are user-contributed, so a broad "Creative Commons" match is not enough.
 */
object OpenLicensePolicy {
    private val licenseHref = Regex("""(?i)<a\b[^>]*\bhref\s*=\s*[\"']([^\"']+)[\"']""")
    private val allowedUrl = Regex(
        """^https?://(?:www\.)?creativecommons\.org/(?:licenses/(?:by|by-sa)/(?:1\.0|2\.0|2\.5|3\.0|4\.0)|publicdomain/(?:zero|mark)/1\.0)$""",
        RegexOption.IGNORE_CASE
    )

    /** Wikimedia wraps LicenseUrl values in HTML; extract the href, not the visible link label. */
    fun extractUrlFromMetadata(metadataValue: String?): String? {
        val raw = metadataValue?.trim().orEmpty()
        if (raw.isBlank()) return null
        val href = licenseHref.find(raw)?.groupValues?.getOrNull(1)
        return (href ?: raw.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) })
            ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }

    fun permits(licenseUrl: String?): Boolean {
        if (licenseUrl.isNullOrBlank()) return false
        val normalized = licenseUrl.trim()
            .substringBefore('#')
            .substringBefore('?')
            .trimEnd('/')
        return allowedUrl.matches(normalized)
    }
}
