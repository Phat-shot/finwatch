package one.srz.finwatch.mobile.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import one.srz.jellywear.data.JellyfinSession
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.serializer.toUUIDOrNull

private const val ARTWORK_WIDTH = 512
private const val TIMEOUT_MS = 10_000

/** Serves cover art as content:// URIs, downloading each picture once. */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException()
        if (mode != "r") throw SecurityException("Read-only")
        val uid = Binder.getCallingUid()
        if (!CallerPolicy.isAllowed(context, callingPackage.orEmpty(), uid)) throw SecurityException("Not allowed")
        // Parsing as UUID also rules out path traversal in the file name.
        val id = uri.lastPathSegment?.toUUIDOrNull() ?: throw FileNotFoundException(uri.toString())
        val file = File(cacheDir(context), id.toString())
        if (!file.exists()) {
            // The download needs this app's own identity, not the caller's.
            val identity = Binder.clearCallingIdentity()
            try {
                download(JellyfinSession.getInstance(context), id, file)
            } catch (e: IOException) {
                throw FileNotFoundException(e.message)
            } finally {
                Binder.restoreCallingIdentity(identity)
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun download(session: JellyfinSession, id: UUID, target: File) {
        val url = session.imageUrl(id, maxWidth = ARTWORK_WIDTH) ?: throw FileNotFoundException("Not signed in")
        target.parentFile?.mkdirs()
        // Written to the side and renamed, so nobody reads half a picture.
        val temp = File.createTempFile("artwork", null, target.parentFile)
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            session.authorizationHeader()?.let { connection.setRequestProperty("Authorization", it) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw FileNotFoundException("HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { input -> temp.outputStream().use(input::copyTo) }
            if (!temp.renameTo(target)) throw IOException("Could not store artwork")
        } finally {
            temp.delete()
            connection.disconnect()
        }
    }

    override fun getType(uri: Uri): String = "image/*"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        private fun cacheDir(context: Context) = File(context.cacheDir, "artwork")

        fun uriFor(context: Context, id: UUID): Uri =
            Uri.parse("content://${context.packageName}.artwork/$id")

        /** On sign-out: the next account must not see this one's covers. */
        fun clear(context: Context) {
            cacheDir(context).deleteRecursively()
        }
    }
}
