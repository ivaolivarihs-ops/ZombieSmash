package com.remake.zombiesmash.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

enum class ZombieAnimState(
    val fps: Float,
    val loop: Boolean
) {
    IDLE(fps = 1f, loop = true),
    WALKING(fps = 11f, loop = true),
    ATTACKING(fps = 12f, loop = true),
    BUMP(fps = 14f, loop = false),
    GETTING_DRAGGED(fps = 12f, loop = true),
    MID_AIR_DRAGGING(fps = 14f, loop = true),
    DYING_CRAWLING(fps = 11f, loop = false)
}

class SpriteManager(context: Context) {

    // Cached frames normalized to face LEFT (toward the house at x = houseRightX)
    private val leftFrames = mutableMapOf<ZombieAnimState, Array<Bitmap>>()
    // Cached frames mirrored to face RIGHT (when flung/knocked rightward)
    private val rightFrames = mutableMapOf<ZombieAnimState, Array<Bitmap>>()

    // Crisp pixel-art paint (nearest-neighbor filtering, zero anti-alias blur)
    val pixelPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        isDither = false
    }

    private val hitFlashFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, 160f,
                0f, 1f, 0f, 0f, 160f,
                0f, 0f, 1f, 0f, 160f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private val frozenFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                0.65f, 0f, 0f, 0f, 20f,
                0f, 0.95f, 0f, 0f, 75f,
                0f, 0f, 1.35f, 0f, 130f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private val runnerTintFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                1.18f, 0f, 0f, 0f, 18f,
                0f, 0.92f, 0f, 0f, 0f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    private val bruteTintFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                0.82f, 0f, 0f, 0f, 0f,
                0f, 1.05f, 0f, 0f, 10f,
                0f, 0f, 0.78f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    init {
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        // 1. NORMAL ZOMBIE.png (single idle frame, 1173x1341, already faces LEFT)
        loadSingleIdleSprite(context, "zombies/normal/normal_zombie.png", opts)

        // 2. WALKING.png (8 frames of 384x384, faces RIGHT -> mirror for LEFT)
        loadSheet(context, "zombies/normal/walking.png", ZombieAnimState.WALKING, frameCount = 8, sourceFacesLeft = false, opts)

        // 3. Attacking.png (8 frames of 384x384, already faces LEFT)
        loadSheet(context, "zombies/normal/attacking.png", ZombieAnimState.ATTACKING, frameCount = 8, sourceFacesLeft = true, opts)

        // 4. bump to wall and other zombie.png (8 frames of 384x384, faces RIGHT -> mirror for LEFT)
        loadSheet(context, "zombies/normal/bump.png", ZombieAnimState.BUMP, frameCount = 8, sourceFacesLeft = false, opts)

        // 5. getting dragged.png (8 frames of 384x384, faces RIGHT -> mirror for LEFT)
        loadSheet(context, "zombies/normal/getting_dragged.png", ZombieAnimState.GETTING_DRAGGED, frameCount = 8, sourceFacesLeft = false, opts)

        // 6. Mid-Air Dragging Animation..png (8 frames of 384x384, faces RIGHT -> mirror for LEFT)
        loadSheet(context, "zombies/normal/mid_air_dragging.png", ZombieAnimState.MID_AIR_DRAGGING, frameCount = 8, sourceFacesLeft = false, opts)

        // 7. zombie dying and crawling.png (8 frames of 384x384, faces RIGHT -> mirror for LEFT)
        loadSheet(context, "zombies/normal/dying_crawling.png", ZombieAnimState.DYING_CRAWLING, frameCount = 8, sourceFacesLeft = false, opts)
    }

    private fun loadSingleIdleSprite(context: Context, assetPath: String, opts: BitmapFactory.Options) {
        val raw = context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) } ?: return
        // Normalize into a 384x384 canvas with foot baseline aligned at y=346 to match the 8-frame sheets
        val cellSize = 384
        val leftFrame = Bitmap.createBitmap(cellSize, cellSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(leftFrame)

        // Crop non-transparent bounds from NORMAL ZOMBIE.png (x: 97..1094, y: 96..1314)
        // Preserve aspect ratio without stretching
        val srcRect = Rect(90, 90, 1100, 1320)
        val srcW = srcRect.width().toFloat()
        val srcH = srcRect.height().toFloat()
        val targetH = 304f // Matches standing height (y=42..346) in WALKING/ATTACKING sheets
        val scale = targetH / srcH
        val targetW = srcW * scale
        val left = (cellSize - targetW) * 0.5f
        val top = 346f - targetH
        val dstRect = RectF(left, top, left + targetW, 346f)

        canvas.drawBitmap(raw, srcRect, dstRect, pixelPaint)
        raw.recycle()

        val rightFrame = flipHorizontal(leftFrame)
        leftFrames[ZombieAnimState.IDLE] = arrayOf(leftFrame)
        rightFrames[ZombieAnimState.IDLE] = arrayOf(rightFrame)
    }

    private fun loadSheet(
        context: Context,
        assetPath: String,
        state: ZombieAnimState,
        frameCount: Int,
        sourceFacesLeft: Boolean,
        opts: BitmapFactory.Options
    ) {
        val sheet = context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) } ?: return
        val frameW = sheet.width / frameCount
        val frameH = sheet.height

        val leftArr = Array(frameCount) { i ->
            val rawFrame = Bitmap.createBitmap(sheet, i * frameW, 0, frameW, frameH)
            if (sourceFacesLeft) {
                rawFrame
            } else {
                val flipped = flipHorizontal(rawFrame)
                rawFrame.recycle()
                flipped
            }
        }
        val rightArr = Array(frameCount) { i ->
            flipHorizontal(leftArr[i])
        }

        sheet.recycle()
        leftFrames[state] = leftArr
        rightFrames[state] = rightArr
    }

    private fun flipHorizontal(src: Bitmap): Bitmap {
        val m = Matrix().apply {
            preScale(-1f, 1f, src.width * 0.5f, src.height * 0.5f)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, false)
    }

    fun getFrame(state: ZombieAnimState, frameIndex: Int, facingLeft: Boolean): Bitmap? {
        val bank = if (facingLeft) leftFrames else rightFrames
        val frames = bank[state] ?: return null
        if (frames.isEmpty()) return null
        val safeIdx = frameIndex.coerceIn(0, frames.size - 1)
        return frames[safeIdx]
    }

    fun getFrameCount(state: ZombieAnimState): Int {
        return leftFrames[state]?.size ?: 1
    }

    fun configurePaintForZombie(zombie: Zombie) {
        pixelPaint.colorFilter = when {
            zombie.hitFlashTimer > 0f -> hitFlashFilter
            zombie.isFrozen -> frozenFilter
            zombie.type == ZombieType.RUNNER -> runnerTintFilter
            zombie.type == ZombieType.BRUTE -> bruteTintFilter
            else -> null
        }
    }

    fun release() {
        val allBitmaps = mutableSetOf<Bitmap>()
        leftFrames.values.forEach { arr -> arr.forEach { allBitmaps.add(it) } }
        rightFrames.values.forEach { arr -> arr.forEach { allBitmaps.add(it) } }
        leftFrames.clear()
        rightFrames.clear()
        allBitmaps.forEach { if (!it.isRecycled) it.recycle() }
    }
}
