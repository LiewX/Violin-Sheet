package com.violinsheet.feature.annotation.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinkUrlTest {
    private val noScheme = "Start with http:// or https://"
    private val noHost = "Not a web address"

    @Test fun httpAndHttpsAreAcceptedInAnyCase() {
        assertNull(linkError("http://a.org"))
        assertNull(linkError("HTTPS://A.org/x"))
        assertNull(linkError("  https://a.org:8080/x?y#z  "))
    }

    @Test fun otherSchemesOrNoneAskForHttp() {
        listOf("ftp://x.org", "mailto:a@b.c", "javascript:alert(1)", "imslp.org").forEach {
            assertEquals(noScheme, linkError(it), it)
        }
    }

    @Test fun missingHostOrSpaceIsNotAWebAddress() {
        listOf("https://", "https:// x.org", "https://a b.org", "https://a.org:x", "https:///x").forEach {
            assertEquals(noHost, linkError(it), it)
        }
    }

    @Test fun blankHasNoError() {
        assertNull(linkError(""))
        assertNull(linkError("   "))
    }

    @Test fun normalisedLowersTheSchemeOnly() {
        assertEquals("https://A.org/X", normalisedLink("  HTTPS://A.org/X "))
        assertEquals("imslp.org", normalisedLink("imslp.org"))
    }

    @Test fun siteIsTheBareHost() {
        assertEquals("imslp.org", linkSite("https://www.imslp.org/wiki/x?a#b"))
        assertEquals("example.com", linkSite("http://user@Example.COM:8080/"))
        assertEquals("imslp.org", linkSite("https://imslp.org"))
    }
}
