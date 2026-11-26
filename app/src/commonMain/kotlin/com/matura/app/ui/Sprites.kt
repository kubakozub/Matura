package com.matura.app.ui

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.matura.app.game.GameEngine
import com.matura.app.model.Texture
import kotlin.math.roundToInt

/**
 * Pixel-art sprites from the original asset pack.
 *
 * The pack ships 1x (16x16 base grid) for the game and 4x for previews, and states
 * plainly: scale nearest-neighbour only. So the 1x files live in `drawable-nodpi`,
 * where Android will not resample them on load, and every draw call passes
 * [FilterQuality.None]. Any smoothing here would turn crisp pixel art to mush.
 */

/** The three frames the pack ships per monster: idle, second walk frame, death. */
class MonsterArt(val idle: ImageBitmap, val walk: ImageBitmap, val death: ImageBitmap)

class Sprites(
    val turretBase: ImageBitmap,
    val turretBarrel: ImageBitmap,
    val muzzleFlash: ImageBitmap,
    val bulletBasic: ImageBitmap,
    val bulletMid: ImageBitmap,
    val crateAmmo: ImageBitmap,
    val armorPlate: ImageBitmap,
    val armorPlateLarge: ImageBitmap,
    val hitFlash: ImageBitmap,
    val bannerLevelUp: ImageBitmap,
    val heart: ImageBitmap,
    val heartEmpty: ImageBitmap,
    val coin: ImageBitmap,
    val iconTarget: ImageBitmap,
    val badgeX2: ImageBitmap,
    val badgeX3: ImageBitmap,
    val badgeX5: ImageBitmap,
    private val tilesGrass: List<ImageBitmap>,
    private val tilesNight: List<ImageBitmap>,
    private val tilesSand: List<ImageBitmap>,
    private val monsters: List<MonsterArt>,
) {
    fun tiles(t: Texture): List<ImageBitmap> = when (t) {
        Texture.CLASSIC -> tilesGrass
        Texture.NIGHT -> tilesNight
        Texture.DESERT -> tilesSand
    }

    fun badge(multiplier: Int): ImageBitmap? = when {
        multiplier >= 5 -> badgeX5
        multiplier >= 3 -> badgeX3
        multiplier >= 2 -> badgeX2
        else -> null
    }

    fun art(level: Int, variant: Int): MonsterArt {
        val tier = when {
            level <= 2 -> 0
            level <= 4 -> if (variant % 2 == 0) 0 else 1
            level <= 6 -> if (variant % 2 == 0) 1 else 2
            level <= 8 -> if (variant % 2 == 0) 2 else 3
            level <= 10 -> if (variant % 2 == 0) 3 else 4
            level <= 12 -> if (variant % 2 == 0) 4 else 5
            else -> if (variant % 2 == 0) 6 else 7
        }
        return monsters[tier]
    }

    /** Alternates the two walk frames; [phase] staggers monsters so they do not march in lockstep. */
    fun walkFrame(art: MonsterArt, elapsed: Float, phase: Int): ImageBitmap {
        val step = (elapsed / GameEngine.WALK_FRAME_TIME).toInt() + phase
        return if (step % 2 == 0) art.idle else art.walk
    }

    /** Bigger plate for the 20x20 boss, which the standard 14x8 one looks lost on. */
    fun armorFor(level: Int, variant: Int): ImageBitmap =
        if (art(level, variant) === monsters[7]) armorPlateLarge else armorPlate
}

@Composable
private fun monsterArt(idle: Obraz, walk: Obraz, death: Obraz) = MonsterArt(
    obraz(idle),
    obraz(walk),
    obraz(death),
)

@Composable
fun rememberSprites(): Sprites {
    val turretBase = obraz(Px.turret_base)
    val turretBarrel = obraz(Px.turret_barrel)
    val muzzleFlash = obraz(Px.muzzle_flash)
    val bulletBasic = obraz(Px.bullet_basic)
    val bulletMid = obraz(Px.bullet_mid)
    val crateAmmo = obraz(Px.crate_ammo)
    val armorPlate = obraz(Px.armor_plate)
    val armorPlateLarge = obraz(Px.armor_plate_large)
    val hitFlash = obraz(Px.hit_flash)
    val banner = obraz(Px.banner_levelup)
    val heart = obraz(Px.heart)
    val heartEmpty = obraz(Px.heart_empty)
    val coin = obraz(Px.coin)
    val iconTarget = obraz(Px.icon_target)
    val badgeX2 = obraz(Px.badge_x2)
    val badgeX3 = obraz(Px.badge_x3)
    val badgeX5 = obraz(Px.badge_x5)

    val grass = listOf(
        obraz(Px.tile_grass),
        obraz(Px.tile_grass_2),
        obraz(Px.tile_grass_3),
    )
    val night = listOf(
        obraz(Px.tile_night),
        obraz(Px.tile_night_2),
        obraz(Px.tile_night_3),
    )
    val sand = listOf(
        obraz(Px.tile_sand),
        obraz(Px.tile_sand_2),
        obraz(Px.tile_sand_3),
    )

    val monsters = listOf(
        monsterArt(Px.slime, Px.slime_f2, Px.slime_death),
        monsterArt(Px.slime_purple, Px.slime_purple_f2, Px.slime_purple_death),
        monsterArt(Px.slime_red, Px.slime_red_f2, Px.slime_red_death),
        monsterArt(Px.bat, Px.bat_f2, Px.bat_death),
        monsterArt(Px.spider, Px.spider_f2, Px.spider_death),
        monsterArt(Px.ghost, Px.ghost_f2, Px.ghost_death),
        monsterArt(Px.brute, Px.brute_f2, Px.brute_death),
        monsterArt(Px.boss, Px.boss_f2, Px.boss_death),
    )

    return remember(turretBase) {
        Sprites(
            turretBase, turretBarrel, muzzleFlash,
            bulletBasic, bulletMid,
            crateAmmo, armorPlate, armorPlateLarge, hitFlash, banner,
            heart, heartEmpty, coin, iconTarget,
            badgeX2, badgeX3, badgeX5,
            grass, night, sand, monsters,
        )
    }
}

// ---- draw helpers ----------------------------------------------------------

/**
 * Pamiec kafelkowanego tla planszy: renderuje ~120 kafelkow RAZ przy zmianie rozmiaru okna
 * albo motywu i w kolejnych klatkach rysuje jedna bitmape zamiast 120 wywolan `drawImage`.
 */
class TiledBackgroundCache {
    private var width = 0
    private var height = 0
    private var step = 0
    private var texture: Texture? = null
    private var bitmap: ImageBitmap? = null
    private val drawScope = CanvasDrawScope()

    fun draw(
        target: DrawScope,
        texture: Texture,
        fieldColor: Color,
        tiles: List<ImageBitmap>,
        approxSize: Float,
    ) {
        val w = target.size.width.toInt()
        val h = target.size.height.toInt()
        if (w <= 0 || h <= 0) return
        val tileStep = approxSize.roundToInt().coerceAtLeast(8)
        var bmp = bitmap
        if (bmp == null || width != w || height != h || step != tileStep || this.texture != texture) {
            bmp = runCatching {
                ImageBitmap(w, h).also { fresh ->
                    drawScope.draw(
                        density = Density(target.density, target.fontScale),
                        layoutDirection = LayoutDirection.Ltr,
                        canvas = Canvas(fresh),
                        size = Size(w.toFloat(), h.toFloat()),
                    ) {
                        drawRect(color = fieldColor)
                        drawTiledBackground(tiles, approxSize)
                    }
                }
            }.getOrNull()
            width = w
            height = h
            step = tileStep
            this.texture = texture
            bitmap = bmp
        }
        if (bmp != null) {
            target.drawImage(
                image = bmp,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(w, h),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w, h),
                filterQuality = FilterQuality.None,
            )
        } else {
            target.drawRect(color = fieldColor)
            target.drawTiledBackground(tiles, approxSize)
        }
    }
}

/**
 * Fills the whole draw area with repeating tiles, mixing the variants the pack ships so
 * the ground does not read as one stamp repeated.
 */
fun DrawScope.drawTiledBackground(tiles: List<ImageBitmap>, approxSize: Float) {
    if (tiles.isEmpty()) return
    val step = approxSize.roundToInt().coerceAtLeast(8)
    val w = size.width.toInt()
    val h = size.height.toInt()
    var row = 0
    var ty = 0
    while (ty < h) {
        var col = 0
        var tx = 0
        while (tx < w) {
            // deterministic scatter: same cell always gets the same variant, no flicker
            val pick = ((col * 7 + row * 13) xor (col * row * 3)) % tiles.size
            val tile = tiles[if (pick < 0) -pick else pick]
            drawImage(
                image = tile,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(tile.width, tile.height),
                dstOffset = IntOffset(tx, ty),
                dstSize = IntSize(step, step),
                filterQuality = FilterQuality.None,
            )
            tx += step
            col++
        }
        ty += step
        row++
    }
}

/** Draws a sprite centred on (cx, cy), scaled to [height] px, aspect preserved. */
fun DrawScope.drawSprite(
    sprite: ImageBitmap,
    cx: Float,
    cy: Float,
    height: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    val scale = height / sprite.height
    val w = (sprite.width * scale).roundToInt().coerceAtLeast(1)
    val h = height.roundToInt().coerceAtLeast(1)
    drawImage(
        image = sprite,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(sprite.width, sprite.height),
        dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt()),
        dstSize = IntSize(w, h),
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.None,
    )
}

/**
 * Draws a sprite rotated about a pivot, with the sprite's left edge at the pivot —
 * how the pack expects the turret barrel to be mounted on its base.
 */
fun DrawScope.drawSpriteRotatedFromPivot(
    sprite: ImageBitmap,
    pivotX: Float,
    pivotY: Float,
    height: Float,
    angleDeg: Float,
    inset: Float = 0f,
) {
    val scale = height / sprite.height
    val w = (sprite.width * scale).roundToInt().coerceAtLeast(1)
    val h = height.roundToInt().coerceAtLeast(1)
    rotate(degrees = angleDeg, pivot = Offset(pivotX, pivotY)) {
        drawImage(
            image = sprite,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(sprite.width, sprite.height),
            dstOffset = IntOffset((pivotX - inset).roundToInt(), (pivotY - h / 2f).roundToInt()),
            dstSize = IntSize(w, h),
            filterQuality = FilterQuality.None,
        )
    }
}

/** Image composable that never smooths — for sprites inside normal Compose layouts. */
@Composable
fun PixelImage(
    sprite: ImageBitmap,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    Image(
        bitmap = sprite,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.None,
    )
}

@Composable
fun pixel(id: Obraz): ImageBitmap = obraz(id)
