package com.hasharferyf.yttune

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*

internal object Credits {
    private fun Context.dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    fun banner(c: Context) = TextView(c).apply {
        setText(R.string.upstream_credit)
        textDirection = View.TEXT_DIRECTION_LTR
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(-1)
        setBackgroundColor(0xff7a001b.toInt())
        setPadding(c.dp(6), c.dp(4), c.dp(6), c.dp(4))
    }

    fun panel(c: Context, launch: Boolean) = ScrollView(c).apply {
        isFillViewport = true
        isClickable = true
        setBackgroundColor(0xff121218.toInt())
        addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = c.dp(18)
            setPadding(pad, pad, pad, pad)
            fun line(value: String, size: Float, color: Int = -1) {
                addView(TextView(c).apply {
                    text = value
                    textSize = size
                    gravity = Gravity.CENTER
                    setTextColor(color)
                    if (size >= 19f) typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, c.dp(5), 0, c.dp(5))
                })
            }
            if (launch) addView(ImageView(c).apply {
                setImageResource(R.drawable.ic_launcher)
            }, c.dp(60), c.dp(60))
            line(c.getString(if (launch) R.string.app_name else R.string.about_title), 24f)
            line(c.getString(R.string.extension_author), 16f, 0xffffaabc.toInt())
            line("tsoolgee", 28f)
            if (launch) line(c.getString(R.string.upstream_credit), 19f)
            line(c.getString(R.string.app_author), 16f, 0xffffaabc.toInt())
            line(c.getString(R.string.developer), 21f)
            if (!launch) {
                for (file in listOf("LICENSE", "LAME-LICENSE.txt")) {
                    line(c.assets.open(file).bufferedReader().use { it.readText() }, 14f)
                }
            }
        })
    }
}
