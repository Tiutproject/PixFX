package com.example.pixfx.data

import android.graphics.Bitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Inflater

/** Pembaca QR brush ibisPaint (IPBZ). Offset dari riset tidak resmi WhatTheBrush (MIT). */
object IbisBrush {
    data class Result(val width: Float, val opacity: Float)

    fun read(bmp: Bitmap): Result {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val qr = MultiFormatReader().decode(
            BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bmp.width, bmp.height, px))),
            mapOf(DecodeHintType.TRY_HARDER to true),
        )
        val out = ByteArrayOutputStream()
        (qr.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>)?.forEach { out.write(it as ByteArray) }
        val raw = out.toByteArray()
        require(raw.size > 8 && String(raw, 0, 4, Charsets.US_ASCII) == "IPBZ")

        val inflater = Inflater(true)
        inflater.setInput(raw, 8, raw.size - 8)
        val data = ByteArray(65536)
        var n = 0
        while (!inflater.finished() && n < data.size) {
            val r = inflater.inflate(data, n, data.size - n)
            if (r == 0) break
            n += r
        }
        inflater.end()
        require(n >= 0x28)
        val b = ByteBuffer.wrap(data, 0, n)
        val width = b.getFloat(0x14)
        val opacity = b.getFloat(0x24)
        require(width > 0f && width <= 2000f && opacity >= 0f && opacity <= 1f)
        return Result(width, opacity.coerceAtLeast(0.05f))
    }
}
