package com.softyfy.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkUpdaterTest {

    @Test
    fun newer_release_is_accepted() {
        assertTrue(ApkUpdater.isNewerVersion(downloadedVersionCode = 6, installedVersionCode = 4))
    }

    @Test
    fun stale_or_downgrade_release_is_rejected() {
        assertFalse(ApkUpdater.isNewerVersion(downloadedVersionCode = 4, installedVersionCode = 6))
        assertFalse(ApkUpdater.isNewerVersion(downloadedVersionCode = 6, installedVersionCode = 6))
    }
}
