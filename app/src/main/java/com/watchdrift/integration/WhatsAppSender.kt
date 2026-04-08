package com.watchdrift.integration

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.watchdrift.R
import java.io.File

object WhatsAppSender {
    private const val WHATSAPP_PACKAGE = "com.whatsapp"

    fun sendImageWithPrompt(context: Context, imageFile: File, prompt: String): Result<Unit> {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, prompt)
                setPackage(WHATSAPP_PACKAGE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            context.startActivity(Intent.createChooser(intent, context.getString(R.string.whatsapp_chooser_title)))
        }
    }
}
