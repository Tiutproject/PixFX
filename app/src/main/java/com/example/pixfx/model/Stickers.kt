package com.example.pixfx.model

/** Stiker vektor: path SVG dalam kotak 0..100. */
data class VectorSticker(val label: String, val pathData: String, val color: Int)

object Stickers {
    val vectors = listOf(
        VectorSticker("♥", "M50 88 C10 58 5 30 25 18 C38 10 48 18 50 28 C52 18 62 10 75 18 C95 30 90 58 50 88 Z", 0xFFE53935.toInt()),
        VectorSticker("➜", "M5 38 H55 V15 L95 50 L55 85 V62 H5 Z", 0xFF43A047.toInt()),
        VectorSticker("💬", "M15 15 H85 Q95 15 95 25 V60 Q95 70 85 70 H45 L25 90 V70 H15 Q5 70 5 60 V25 Q5 15 15 15 Z", 0xFFFFFFFF.toInt()),
        VectorSticker("☁", "M25 75 C8 75 5 52 22 48 C20 28 45 20 55 35 C65 25 88 32 82 52 C98 55 95 75 78 75 Z", 0xFF90CAF9.toInt()),
        VectorSticker("⚡", "M58 5 L20 55 H45 L38 95 L80 42 H55 Z", 0xFFFDD835.toInt()),
    )

    val shapes = listOf(
        VectorSticker("△", "M50 8 L94 88 H6 Z", 0xFF2563FF.toInt()),
        VectorSticker("⬡", "M50 5 L90 27 L90 73 L50 95 L10 73 L10 27 Z", 0xFF2563FF.toInt()),
        VectorSticker("⬠", "M50 5 L95 38 L78 92 L22 92 L5 38 Z", 0xFF2563FF.toInt()),
        VectorSticker("◇", "M50 4 L94 50 L50 96 L6 50 Z", 0xFF2563FF.toInt()),
        VectorSticker("✚", "M38 6 H62 V38 H94 V62 H62 V94 H38 V62 H6 V38 H38 Z", 0xFF2563FF.toInt()),
    )

    val emojis = listOf(
        "😀", "😂", "😍", "😎", "🥳", "😭", "😡", "🤔", "👍", "👏", "🙏", "💪",
        "❤️", "🔥", "✨", "🎉", "🎁", "🌟", "💯", "🌈", "☀️", "🌙", "🌸", "🍕",
        "🎵", "📷", "🚀", "🏆", "🐶", "🐱", "🦋", "🍀",
    )
}
