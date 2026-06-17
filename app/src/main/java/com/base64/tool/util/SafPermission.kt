package com.base64.tool.util

import android.content.Context
import android.content.Intent
import android.net.Uri

object SafPermission {

    fun takePersistableRead(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // ignored
        }
    }

    fun takePersistableReadWrite(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // ignored
        }
    }

    fun isPersistableUriGranted(context: Context, uri: Uri): Boolean {
        val perms = context.contentResolver.persistedUriPermissions
        return perms.any { it.uri == uri && it.isReadPermission }
    }
}
