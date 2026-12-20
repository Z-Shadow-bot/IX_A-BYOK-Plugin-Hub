package com.xianyu.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** 原生配置页用的小控件工厂（View 直接搭，不依赖 XML 布局）。 */
object UiKit {
    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    fun rounded(
        context: Context,
        fill: Int,
        radiusDp: Int = 12,
        stroke: Int? = null,
        strokeWidthDp: Int = 1,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, radiusDp).toFloat()
        setColor(fill)
        if (stroke != null) setStroke(dp(context, strokeWidthDp), stroke)
    }

    fun ripple(context: Context, content: GradientDrawable, rippleColor: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(rippleColor), content, null)

    fun label(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.parseColor("#5B6B84"))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun hint(context: Context, text: String, color: String = "#7C8AA0"): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(Color.parseColor(color))
        setLineSpacing(dp(context, 4).toFloat(), 1f)
    }

    fun title(context: Context, text: String, sizeSp: Float = 20f): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(Color.parseColor("#0F172A"))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun body(context: Context, text: String, color: String = "#5B6B84"): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(Color.parseColor(color))
        setLineSpacing(dp(context, 5).toFloat(), 1f)
    }

    fun field(
        context: Context,
        initial: String,
        placeholder: String,
        secret: Boolean = false,
        numeric: Boolean = false,
    ): EditText = EditText(context).apply {
        setText(initial)
        hint = placeholder
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.parseColor("#0F172A"))
        setHintTextColor(Color.parseColor("#9AA7B8"))
        isSingleLine = true
        background = rounded(context, Color.WHITE, 10, Color.parseColor("#D8E1EE"), 1)
        setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        inputType = when {
            secret -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            numeric -> android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            else -> android.text.InputType.TYPE_CLASS_TEXT
        }
        if (secret) {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
    }

    fun primaryButton(context: Context, text: String, onClick: () -> Unit): TextView =
        actionButton(context, text, "#2D73EB", "#FFFFFF", onClick, null)

    fun ghostButton(context: Context, text: String, onClick: () -> Unit): TextView =
        actionButton(context, text, "#FFFFFF", "#2D73EB", onClick, "#C7D7EF")

    fun linkButton(context: Context, text: String, color: String = "#DC2626", onClick: () -> Unit): TextView =
        TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor(color))
            gravity = Gravity.CENTER
            setPadding(0, dp(context, 12), 0, dp(context, 12))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun actionButton(
        context: Context,
        text: String,
        fill: String,
        textColor: String,
        onClick: () -> Unit,
        stroke: String?,
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.parseColor(textColor))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
        background = ripple(
            context,
            rounded(context, Color.parseColor(fill), 12, stroke?.let { Color.parseColor(it) }, 1),
            Color.parseColor("#332D73EB"),
        )
        isClickable = true
        setOnClickListener { onClick() }
    }

    fun space(context: Context, heightDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, heightDp))
    }

    fun card(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(context, Color.WHITE, 16, Color.parseColor("#E2E8F0"), 1)
        setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16))
    }
}
