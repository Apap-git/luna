package com.luna.hifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLicensePolicyTest {
    @Test
    fun acceptsPermissiveCreativeCommonsAndPublicDomainUrls() {
        assertTrue(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by/4.0/"))
        assertTrue(OpenLicensePolicy.permits("http://creativecommons.org/licenses/by-sa/3.0"))
        assertTrue(OpenLicensePolicy.permits("https://creativecommons.org/publicdomain/zero/1.0/"))
        assertTrue(OpenLicensePolicy.permits("https://creativecommons.org/publicdomain/mark/1.0/"))
    }

    @Test
    fun rejectsNonCommercialNoDerivativesAndUnknownLicences() {
        assertFalse(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by-nc/4.0/"))
        assertFalse(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by-nd/4.0/"))
        assertFalse(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by-nc-sa/4.0/"))
        assertFalse(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by-nc-nd/4.0/"))
        assertFalse(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by/99.0/"))
        assertFalse(OpenLicensePolicy.permits("https://example.com/public-domain"))
        assertFalse(OpenLicensePolicy.permits(null))
    }

    @Test
    fun extractsWikimediaLicenseHrefInsteadOfVisibleAnchorText() {
        val html = """<a href="https://creativecommons.org/licenses/by-sa/4.0/" title="License">Creative Commons Attribution-ShareAlike 4.0</a>"""
        val url = OpenLicensePolicy.extractUrlFromMetadata(html)
        assertEquals("https://creativecommons.org/licenses/by-sa/4.0/", url)
        assertTrue(OpenLicensePolicy.permits(url))
        assertFalse(OpenLicensePolicy.permits("Creative Commons Attribution-ShareAlike 4.0"))
    }

    @Test
    fun ignoresTrailingSlashQueryAndFragment() {
        assertTrue(OpenLicensePolicy.permits("https://creativecommons.org/licenses/by/4.0/?ref=archive#legal"))
    }
}
