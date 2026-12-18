package com.example.pixfx.model

import android.content.Context
import androidx.annotation.StringRes
import com.example.pixfx.R

data class TemplateDef(@StringRes val nameRes: Int, val w: Int, val h: Int, val build: (Context) -> EditorState)

object Templates {
    private fun txt(id: Long, ctx: Context, @StringRes r: Int, x: Float, y: Float, size: Float, color: Int, bold: Boolean = true) =
        LayerRenderer.measureText(Layer(id = id, type = LayerType.TEXT, name = "Text", x = x, y = y, w = 100f, h = 100f,
            text = ctx.getString(r), fill = color, textSize = size, bold = bold))

    private fun shape(id: Long, type: LayerType, x: Float, y: Float, w: Float, h: Float, color: Int, corner: Float = 0f) =
        Layer(id = id, type = type, name = type.name, x = x, y = y, w = w, h = h, fill = color, corner = corner)

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF0B0B0C.toInt()
    private const val YELLOW = 0xFFFFD54F.toInt()

    val all = listOf(
        TemplateDef(R.string.tpl_quote, 1080, 1080) { c ->
            EditorState(
                layers = listOf(
                    txt(1, c, R.string.tpl_text_quote, 540f, 500f, 130f, WHITE),
                    shape(2, LayerType.RECT, 540f, 760f, 160f, 10f, YELLOW),
                    txt(3, c, R.string.tpl_text_sub, 540f, 850f, 54f, 0xFFA0A0A8.toInt(), bold = false),
                ), docW = 1080, docH = 1080, background = BLACK)
        },
        TemplateDef(R.string.tpl_story, 1080, 1920) { c ->
            EditorState(
                layers = listOf(
                    shape(1, LayerType.ELLIPSE, 540f, 760f, 820f, 820f, BLACK),
                    txt(2, c, R.string.tpl_text_title, 540f, 760f, 150f, WHITE),
                    txt(3, c, R.string.tpl_text_sub, 540f, 1330f, 72f, BLACK, bold = false),
                    shape(4, LayerType.RECT, 540f, 1560f, 480f, 20f, BLACK, 10f),
                ), docW = 1080, docH = 1920, background = 0xFFF2F2F2.toInt())
        },
        TemplateDef(R.string.tpl_thumb, 1920, 1080) { c ->
            EditorState(
                layers = listOf(
                    shape(1, LayerType.ELLIPSE, 1480f, 540f, 700f, 700f, 0xFF2E2E32.toInt()),
                    shape(2, LayerType.STAR, 1480f, 540f, 380f, 380f, WHITE),
                    txt(3, c, R.string.tpl_text_title, 640f, 470f, 230f, WHITE),
                    shape(4, LayerType.RECT, 420f, 680f, 520f, 18f, YELLOW),
                ), docW = 1920, docH = 1080, background = 0xFF1A1A1D.toInt())
        },
        TemplateDef(R.string.tpl_sale, 1080, 1350) { c ->
            EditorState(
                layers = listOf(
                    txt(1, c, R.string.tpl_text_sale, 540f, 500f, 400f, BLACK),
                    shape(2, LayerType.RECT, 540f, 880f, 780f, 170f, BLACK, 85f),
                    txt(3, c, R.string.tpl_text_deal, 540f, 880f, 96f, WHITE),
                    txt(4, c, R.string.tpl_text_note, 540f, 1100f, 56f, BLACK, bold = false),
                ), docW = 1080, docH = 1350, background = YELLOW)
        },
    )
}
