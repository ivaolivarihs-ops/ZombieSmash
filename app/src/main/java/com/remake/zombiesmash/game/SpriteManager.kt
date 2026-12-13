package com.remake.zombiesmash.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.json.JSONObject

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

data class RigAnchors(
    val headX: Float, val headY: Float,
    val torsoX: Float, val torsoY: Float,
    val hipsX: Float, val hipsY: Float
)

class SpriteManager(context: Context) {

    // Normal pixel-art frames normalized to face LEFT and mirrored to face RIGHT
    private val leftFrames = mutableMapOf<ZombieAnimState, Array<Bitmap>>()
    private val rightFrames = mutableMapOf<ZombieAnimState, Array<Bitmap>>()

    // Muscular Zombie Mixamo FBX-baked sprite sheets (512x512 cells, natively facing RIGHT)
    private val muscularLeftFrames = mutableMapOf<MuscularClip, Array<Bitmap>>()
    private val muscularRightFrames = mutableMapOf<MuscularClip, Array<Bitmap>>()
    private val muscularAnchors = mutableMapOf<MuscularClip, List<RigAnchors>>()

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

        // Standard 384x384 pixel-art zombie sheets
        loadSingleIdleSprite(context, "zombies/normal/normal_zombie.png", opts)
        loadSheet(context, "zombies/normal/walking.png", ZombieAnimState.WALKING, frameCount = 8, sourceFacesLeft = false, opts)
        loadSheet(context, "zombies/normal/attacking.png", ZombieAnimState.ATTACKING, frameCount = 8, sourceFacesLeft = true, opts)
        loadSheet(context, "zombies/normal/bump.png", ZombieAnimState.BUMP, frameCount = 8, sourceFacesLeft = false, opts)
        loadSheet(context, "zombies/normal/getting_dragged.png", ZombieAnimState.GETTING_DRAGGED, frameCount = 8, sourceFacesLeft = false, opts)
        loadSheet(context, "zombies/normal/mid_air_dragging.png", ZombieAnimState.MID_AIR_DRAGGING, frameCount = 8, sourceFacesLeft = false, opts)
        loadSheet(context, "zombies/normal/dying_crawling.png", ZombieAnimState.DYING_CRAWLING, frameCount = 8, sourceFacesLeft = false, opts)

        // Muscular Zombie Mixamo FBX-baked 512x512 sheets + skeletal anchor metadata
        loadMuscularRig(context, opts)
    }

    private fun loadMuscularRig(context: Context, opts: BitmapFactory.Options) {
        try {
            val jsonStr = context.assets.open("zombies/muscular/rig_anchors.json").bufferedReader().use { it.readText() }
            val root = JSONObject(jsonStr)
            val clipsObj = root.getJSONObject("clips")

            for (clip in MuscularClip.values()) {
                val clipMeta = clipsObj.optJSONObject(clip.key) ?: continue
                val frameCount = clipMeta.getInt("frameCount")
                val anchorsJson = clipMeta.getJSONArray("anchors")
                val anchorList = ArrayList<RigAnchors>(anchorsJson.length())

                for (i in 0 until anchorsJson.length()) {
                    val a = anchorsJson.getJSONObject(i)
                    val head = a.getJSONArray("head")
                    val torso = a.getJSONArray("torso")
                    val hips = a.getJSONArray("hips")
                    anchorList.add(
                        RigAnchors(
                            headX = head.getDouble(0).toFloat(),
                            headY = head.getDouble(1).toFloat(),
                            torsoX = torso.getDouble(0).toFloat(),
                            torsoY = torso.getDouble(1).toFloat(),
                            hipsX = hips.getDouble(0).toFloat(),
                            hipsY = hips.getDouble(1).toFloat()
                        )
                    )
                }
                muscularAnchors[clip] = anchorList

                val sheet = context.assets.open("zombies/muscular/${clip.key}.png").use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: continue

                val frameW = sheet.width / frameCount
                val frameH = sheet.height
                // Source Mixamo animations travel along +Z (facing RIGHT); mirror horizontally for LEFT
                val rightArr = Array(frameCount) { i ->
                    Bitmap.createBitmap(sheet, i * frameW, 0, frameW, frameH)
                }
                val leftArr = Array(frameCount) { i ->
                    flipHorizontal(rightArr[i])
                }
                sheet.recycle()
                muscularRightFrames[clip] = rightArr
                muscularLeftFrames[clip] = leftArr
            }
        } catch (_: Exception) {
        }
    }

    private fun loadSingleIdleSprite(context: Context, assetPath: String, opts: BitmapFactory.Options) {
        val raw = context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) } ?: return
        val cellSize = 384
        val leftFrame = Bitmap.createBitmap(cellSize, cellSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(leftFrame)

        val srcRect = Rect(90, 90, 1100, 1320)
        val srcW = srcRect.width().toFloat()
        val srcH = srcRect.height().toFloat()
        val targetH = 304f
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
        return frames[frameIndex.coerceIn(0, frames.size - 1)]
    }

    fun getMuscularFrame(clip: MuscularClip, frameIndex: Int, facingLeft: Boolean): Bitmap? {
        val bank = if (facingLeft) muscularLeftFrames else muscularRightFrames
        val frames = bank[clip] ?: return null
        if (frames.isEmpty()) return null
        return frames[frameIndex.coerceIn(0, frames.size - 1)]
    }

    fun getMuscularFrameCount(clip: MuscularClip): Int {
        return muscularLeftFrames[clip]?.size ?: 1
    }

    fun getMuscularAnchor(clip: MuscularClip, frameIndex: Int): RigAnchors? {
        val list = muscularAnchors[clip] ?: return null
        if (list.isEmpty()) return null
        return list[frameIndex.coerceIn(0, list.size - 1)]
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
        muscularLeftFrames.values.forEach { arr -> arr.forEach { allBitmaps.add(it) } }
        muscularRightFrames.values.forEach { arr -> arr.forEach { allBitmaps.add(it) } }
        leftFrames.clear()
        rightFrames.clear()
        muscularLeftFrames.clear()
        muscularRightFrames.clear()
        allBitmaps.forEach { if (!it.isRecycled) it.recycle() }
    }
}
