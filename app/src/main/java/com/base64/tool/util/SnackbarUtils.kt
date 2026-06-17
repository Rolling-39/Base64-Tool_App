package com.base64.tool.util

import android.view.View
import androidx.core.content.ContextCompat
import com.base64.tool.R
import com.google.android.material.snackbar.Snackbar

object SnackbarUtils {

    /**
     * Show a themed Snackbar anchored above the bottom navigation bar
     * so it doesn't block taps on the tabs. Colors match the #39C5BB theme.
     */
    fun showThemed(
        view: View,
        anchorView: View,
        message: String,
        duration: Int = Snackbar.LENGTH_SHORT
    ) {
        val snackbar = Snackbar.make(view, message, duration)
        snackbar.setAnchorView(anchorView)
        // Theme background to primary, text to on-primary
        val ctx = view.context
        snackbar.setBackgroundTint(ContextCompat.getColor(ctx, R.color.md_primary))
        snackbar.setTextColor(ContextCompat.getColor(ctx, R.color.md_on_primary))
        snackbar.setActionTextColor(ContextCompat.getColor(ctx, R.color.md_on_primary_container))
        snackbar.show()
    }
}
