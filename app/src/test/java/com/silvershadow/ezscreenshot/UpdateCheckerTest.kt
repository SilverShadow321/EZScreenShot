package com.silvershadow.ezscreenshot

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UpdateCheckerTest {
    private fun feed(code: Long, hash: String = "a".repeat(64)) = JSONObject("""{"apps":[{"package":"com.silvershadow.ezscreenshot","platform":"Phone","versionCode":$code,"version":"0.1.0-preview.2","sha256":"$hash","description":"Release information"}]}""")
    @Test fun compareVersionCodesIncludingPreviewReleases() {
        val result = UpdateChecker.readCatalog(feed(2), 1)
        assertTrue(result is UpdateResult.Available)
        assertEquals(2L, (result as UpdateResult.Available).versionCode)
        assertEquals("https://ezapp.store/", result.page)
    }
    @Test fun doNotOfferRollbackOrSameVersion() {
        assertTrue(UpdateChecker.readCatalog(feed(2), 2) is UpdateResult.UpToDate)
        assertTrue(UpdateChecker.readCatalog(feed(1), 2) is UpdateResult.UpToDate)
    }
    @Test fun rejectMissingAppOrInvalidMetadata() {
        assertTrue(UpdateChecker.readCatalog(JSONObject("""{"apps":[]}"""), 1) is UpdateResult.Failed)
        assertTrue(UpdateChecker.readCatalog(feed(0), 1) is UpdateResult.Failed)
        assertTrue(UpdateChecker.readCatalog(feed(2, "bad"), 1) is UpdateResult.Failed)
    }
    @Test fun neverOpenThirdPartyReleasePage() {
        assertEquals(UpdateChecker.RELEASES_PAGE, UpdateChecker.trustedPage("https://example.com/apk"))
        assertEquals(UpdateChecker.RELEASES_PAGE, UpdateChecker.trustedPage("https://ezapp.store.evil.invalid/"))
        assertEquals(UpdateChecker.RELEASES_PAGE, UpdateChecker.trustedPage("http://ezapp.store/"))
    }
}
