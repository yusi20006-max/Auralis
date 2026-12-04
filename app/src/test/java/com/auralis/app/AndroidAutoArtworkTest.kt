package com.auralis.app

import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidAutoArtworkTest {

    private val packageName = "com.auralis.app"

    @Test
    fun acceptsHttpsArtwork() {
        assertTrue(AndroidAutoArtwork.isShareable(
            Uri.parse("https://cdn.example.test/artwork/episode.jpg"),
            packageName,
        ))
    }

    @Test
    fun acceptsOnlyTheAppsFileProviderContentUris() {
        val privateArtwork = Uri.parse("content://com.auralis.app.fileprovider/artwork/cover.jpg")
        val unrelatedProvider = Uri.parse("content://media/external/images/1")

        assertTrue(AndroidAutoArtwork.isShareable(privateArtwork, packageName))
        assertTrue(AndroidAutoArtwork.isAppPrivateContentUri(privateArtwork, packageName))
        assertFalse(AndroidAutoArtwork.isShareable(unrelatedProvider, packageName))
        assertFalse(AndroidAutoArtwork.isAppPrivateContentUri(unrelatedProvider, packageName))
    }

    @Test
    fun appFileProviderAuthorityIsBasedOnTheAppPackageNotControllerPackage() {
        val appPackage = "com.auralis.app"
        val controllerPackage = "com.android.car.media"
        val appArtwork = Uri.parse("content://com.auralis.app.fileprovider/artwork/cover.jpg")

        assertTrue(AndroidAutoArtwork.isShareable(appArtwork, appPackage))
        assertFalse(AndroidAutoArtwork.isShareable(appArtwork, controllerPackage))
    }

    @Test
    fun rejectsPrivateFileUrisAndNonHttpsNetworkUris() {
        assertFalse(AndroidAutoArtwork.isShareable(
            Uri.parse("file:///data/user/0/com.auralis.app/files/artwork/cover.jpg"),
            packageName,
        ))
        assertFalse(AndroidAutoArtwork.isShareable(
            Uri.parse("http://cdn.example.test/artwork/cover.jpg"),
            packageName,
        ))
        assertFalse(AndroidAutoArtwork.isShareable(
            Uri.parse("content://com.auralis.app/other/cover.jpg"),
            packageName,
        ))
    }
}
