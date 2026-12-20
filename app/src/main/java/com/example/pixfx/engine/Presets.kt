package com.example.pixfx.engine

/** Preset Effect+: kumpulan efek nyata yang parameternya tetap bisa diubah setelah diterapkan. */
class Preset(val name: String, val build: (nextId: () -> Long) -> List<Effect>)

object Presets {
    private fun e(id: () -> Long, k: EffectKind, vararg p: Pair<String, Float>) = Effect(id(), k, true, mapOf(*p))

    val all: List<Preset> = listOf(
        // Setara "Copy Background" di Alight Motion: menyalin latar di bawah layer ke dalam bentuk layer,
        // lalu efek berikutnya (blur, warna, glow tepi) hanya memengaruhi area bentuk itu -> kaca buram / lensa.
        Preset("Visual Buffer") { id -> listOf(
            e(id, EffectKind.COPY_BACKGROUND, "opacity" to 100f),
            e(id, EffectKind.GAUSSIAN_BLUR, "radius" to 14f),
            e(id, EffectKind.SATURATION, "amount" to 25f),
            e(id, EffectKind.INNER_GLOW, "radius" to 14f, "intensity" to 120f)) },
        Preset("Bad Signal") { id -> listOf(
            e(id, EffectKind.GLITCH, "amount" to 70f, "slices" to 12f, "seed" to 5f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 10f),
            e(id, EffectKind.VHS_WOBBLE, "amount" to 14f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 35f),
            e(id, EffectKind.SCANLINES, "opacity" to 30f)) },
        Preset("CRT Emulator") { id -> listOf(
            e(id, EffectKind.CRT_CURVE, "amount" to 45f),
            e(id, EffectKind.SCANLINES, "opacity" to 40f, "spacing" to 3f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 3f),
            e(id, EffectKind.LIGHT_GLOW, "radius" to 10f, "intensity" to 60f),
            e(id, EffectKind.VIGNETTE, "darkness" to 60f)) },
        Preset("CRT Monitor") { id -> listOf(
            e(id, EffectKind.CRT_CURVE, "amount" to 30f),
            e(id, EffectKind.SCANLINES, "opacity" to 25f),
            e(id, EffectKind.SATURATION, "amount" to 25f),
            e(id, EffectKind.BRIGHTNESS_CONTRAST, "brightness" to 5f, "contrast" to 20f),
            e(id, EffectKind.VIGNETTE, "darkness" to 50f)) },
        Preset("Clear CRT") { id -> listOf(
            e(id, EffectKind.CRT_CURVE, "amount" to 18f),
            e(id, EffectKind.SCANLINES, "opacity" to 12f, "spacing" to 3f),
            e(id, EffectKind.SHARPEN, "amount" to 60f),
            e(id, EffectKind.LIGHT_GLOW, "radius" to 14f, "intensity" to 40f)) },
        Preset("Film Grain") { id -> listOf(
            e(id, EffectKind.FILM_GRAIN, "amount" to 55f, "size" to 2f),
            e(id, EffectKind.VIGNETTE, "darkness" to 30f),
            e(id, EffectKind.SATURATION, "amount" to -10f)) },
        Preset("Glitch VHS") { id -> listOf(
            e(id, EffectKind.GLITCH, "amount" to 55f, "slices" to 9f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 6f),
            e(id, EffectKind.VHS_WOBBLE, "amount" to 6f),
            e(id, EffectKind.SCANLINES, "opacity" to 25f)) },
        Preset("Old Film") { id -> listOf(
            e(id, EffectKind.COLOR_TEMPERATURE, "temperature" to 40f),
            e(id, EffectKind.SATURATION, "amount" to -45f),
            e(id, EffectKind.BRIGHTNESS_CONTRAST, "brightness" to -5f, "contrast" to 25f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 60f, "size" to 3f),
            e(id, EffectKind.VIGNETTE, "darkness" to 65f)) },
        Preset("TV Analog") { id -> listOf(
            e(id, EffectKind.GAUSSIAN_BLUR, "radius" to 1.2f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 4f),
            e(id, EffectKind.SATURATION, "amount" to -20f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 70f, "size" to 3f, "seed" to 9f),
            e(id, EffectKind.SCANLINES, "opacity" to 35f, "spacing" to 3f)) },
        Preset("VHS") { id -> listOf(
            e(id, EffectKind.VHS_WOBBLE, "amount" to 8f),
            e(id, EffectKind.GAUSSIAN_BLUR, "radius" to 1.5f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 5f),
            e(id, EffectKind.SATURATION, "amount" to 20f),
            e(id, EffectKind.SCANLINES, "opacity" to 20f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 25f)) },
        Preset("VHS Retro") { id -> listOf(
            e(id, EffectKind.COLOR_TEMPERATURE, "temperature" to 30f),
            e(id, EffectKind.SATURATION, "amount" to 35f),
            e(id, EffectKind.VHS_WOBBLE, "amount" to 10f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 7f),
            e(id, EffectKind.LIGHT_GLOW, "radius" to 16f, "intensity" to 70f),
            e(id, EffectKind.SCANLINES, "opacity" to 22f),
            e(id, EffectKind.VIGNETTE, "darkness" to 45f)) },
        Preset("VHS Scanline") { id -> listOf(
            e(id, EffectKind.SCANLINES, "opacity" to 55f, "spacing" to 4f),
            e(id, EffectKind.VHS_WOBBLE, "amount" to 4f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 3f),
            e(id, EffectKind.BRIGHTNESS_CONTRAST, "brightness" to 0f, "contrast" to 15f)) },
        Preset("VHS Signal") { id -> listOf(
            e(id, EffectKind.VHS_WOBBLE, "amount" to 18f, "frequency" to 20f),
            e(id, EffectKind.GLITCH, "amount" to 30f, "slices" to 5f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 9f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 40f)) },
        Preset("VHS Suite") { id -> listOf(
            e(id, EffectKind.COLOR_TEMPERATURE, "temperature" to 15f),
            e(id, EffectKind.VHS_WOBBLE, "amount" to 9f),
            e(id, EffectKind.GAUSSIAN_BLUR, "radius" to 1.2f),
            e(id, EffectKind.RGB_SPLIT, "distance" to 6f),
            e(id, EffectKind.LIGHT_GLOW, "radius" to 12f, "intensity" to 60f),
            e(id, EffectKind.SCANLINES, "opacity" to 28f),
            e(id, EffectKind.FILM_GRAIN, "amount" to 30f),
            e(id, EffectKind.VIGNETTE, "darkness" to 45f)) },
    )
}
