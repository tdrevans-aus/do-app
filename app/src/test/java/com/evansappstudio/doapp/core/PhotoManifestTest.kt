package com.evansappstudio.doapp.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// Spec 19 and Play policy: photos use the system Photo Picker and the system camera app, so Do
// declares no camera, storage or media permission, and the only new component is a private FileProvider.
class PhotoManifestTest {
    private val manifest: String by lazy {
        val candidates = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
        candidates.first { it.isFile }.readText()
    }

    @Test
    fun doDeclaresNoCameraStorageOrMediaPermission() {
        val permissions = Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toList()
        val banned = listOf("CAMERA", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "READ_MEDIA", "MANAGE_EXTERNAL_STORAGE", "ACCESS_MEDIA_LOCATION", "RECORD_AUDIO")
        for (permission in permissions) {
            for (word in banned) assertFalse("$permission is not allowed ($word)", permission.contains(word))
        }
    }

    @Test
    fun theFileProviderIsPrivateAndOnlyReachesTheCameraCacheFolder() {
        val provider = Regex("""<provider[^>]*FileProvider[^>]*>""").find(manifest)?.value ?: error("no FileProvider")
        assertTrue(provider.contains("android:exported=\"false\""))
        assertTrue(provider.contains("android:grantUriPermissions=\"true\""))
        assertTrue(provider.contains("\${applicationId}.photos"))
        val paths = listOf(File("src/main/res/xml/photo_paths.xml"), File("app/src/main/res/xml/photo_paths.xml")).first { it.isFile }.readText()
        assertTrue(paths.contains("<cache-path name=\"camera\" path=\"camera/\" />"))
        assertFalse(paths.contains("files-path"))
        assertFalse(paths.contains("external"))
        assertFalse(paths.contains("root-path"))
    }

    @Test
    fun shareToDoTakesOneImageButNothingElseNew() {
        val share = Regex("""<activity[^>]*\.capture\.ShareActivity[\s\S]*?</activity>""").find(manifest)?.value ?: error("no ShareActivity")
        assertTrue(share.contains("android:mimeType=\"text/plain\""))
        assertTrue(share.contains("android:mimeType=\"image/*\""))
        assertFalse(share.contains("SEND_MULTIPLE"))
        assertFalse(share.contains("video/"))
        assertFalse(share.contains("*/*"))
    }

    @Test
    fun theCameraAppCheckIsAQueryNotAPermission() {
        assertTrue(manifest.contains("android.media.action.IMAGE_CAPTURE"))
    }

    @Test
    fun androidCloudBackupDoesNotTakePhotosSoItCannotOverflowTheDatabaseBackup() {
        val legacy = listOf(File("src/main/res/xml/backup_rules.xml"), File("app/src/main/res/xml/backup_rules.xml")).first { it.isFile }.readText()
        assertFalse(legacy.contains("domain=\"file\""))
        val rules = listOf(File("src/main/res/xml/data_extraction_rules.xml"), File("app/src/main/res/xml/data_extraction_rules.xml")).first { it.isFile }.readText()
        val cloud = rules.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        val transfer = rules.substringAfter("<device-transfer>").substringBefore("</device-transfer>")
        assertFalse(cloud.contains("domain=\"file\""))
        assertTrue(transfer.contains("<include domain=\"file\" path=\"photos\" />"))
    }
}
