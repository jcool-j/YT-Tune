package com.hasharferyf.yttune

import android.content.Context
import android.webkit.WebView
import android.view.View

internal class PlayerView(context: Context) : WebView(context) {
    var keepPlaying = false
        set(value) {
            if (value == field) return
            field = value
            if (windowVisibility != View.VISIBLE)
                super.onWindowVisibilityChanged(if (value) View.VISIBLE else windowVisibility)
        }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(if (keepPlaying) View.VISIBLE else visibility)
    }
}
