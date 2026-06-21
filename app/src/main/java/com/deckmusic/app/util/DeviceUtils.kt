package com.deckmusic.app.util

import android.content.Context

/**
 * Returns true when the current configuration is considered a tablet form factor.
 *
 * Per Requirements 11.3, a device is a tablet when the smallest screen width is at
 * least 600dp. This is a pure configuration check and does not depend on Build.VERSION.
 */
fun isTablet(context: Context): Boolean {
    return context.resources.configuration.smallestScreenWidthDp >= 600
}
