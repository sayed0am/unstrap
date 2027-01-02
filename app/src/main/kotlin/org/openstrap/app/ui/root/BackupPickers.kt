package org.openstrap.app.ui.root

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts

/** The picker's Downloads view, which lists the newest files first, so a zip just saved is at the top. */
private val DOWNLOADS: Uri =
    DocumentsContract.buildDocumentUri("com.android.providers.downloads.documents", "downloads")

/** The file picker for Save a copy, opening on Downloads. */
class SaveBackup : ActivityResultContracts.CreateDocument("application/zip") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, DOWNLOADS)
}

/** The file picker for Restore, opening on the backup folder (a tree URI) when there is one, else on Downloads. */
class PickBackup : ActivityResultContract<Uri?, Uri?>() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, input?.let(::folderDocument) ?: DOWNLOADS)

    private fun folderDocument(tree: Uri): Uri? = runCatching {
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    }.getOrNull()

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}
