package com.remake.zombiesmash.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.random.Random

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val saveManager = SaveManager(context)
    private val sfx = SoundEffects(context)
    private val spriteManager = SpriteManager(context)
    private val engine = GameEngine(saveManager, sfx)

    private var gameThread: Thread? = null
    @Volatile private var isRunning = false
    private var lastMoveTime = System.nanoTime()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spriteSrcRect = Rect(0, 0, 384, 384)
    private val muscularSrcRect = Rect(0, 0, 512, 512)
    private val spriteDstRect = RectF()

    private val customTypeface: Typeface = try {
        Typeface.createFromAsset(context.assets, "survi.ttf")
    } catch (_: Exception) {
        Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    // Interactive UI hitboxes
    private val playBtn = RectF()
    private val pauseBtn = RectF()
    private val resumeBtn = RectF()
    private val quitMenuBtn = RectF()

    private val boulderBtn = RectF()
    private val freezeBtn = RectF()
    private val barricadeBtn = RectF()

    // Shop hitboxes
    private val shopRepairBtn = RectF()
    private val shopArmorBtn = RectF()
    private val shopCooldownBtn = RectF()
    private val shopStompBtn = RectF()
    private val nextDayBtn = RectF()

    init {
        holder.addCallback(this)
        paint.typeface = customTypeface
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        updateLayoutRects(width.toFloat(), height.toFloat())
        resumeGame()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        updateLayoutRects(width.toFloat(), height.toFloat())
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        pauseGame()
    }

    fun resumeGame() {
        if (isRunning) return
        isRunning = true
        if (engine.state == GameState.PLAYING) sfx.startMusic()
        gameThread = Thread(this, "ZombieSmashLoop").apply { start() }
    }

    fun pauseGame() {
        isRunning = false
        sfx.pauseMusic()
        if (engine.state == GameState.PLAYING) {
            engine.state = GameState.PAUSED
        }
        try {
            gameThread?.join(500)
        } catch (_: InterruptedException) {}
        gameThread = null
    }

    private fun updateLayoutRects(w: Float, h: Float) {
        engine.screenWidth = w
        engine.screenHeight = h

        val btnW = 145f
        val btnH = 86f
        val topY = 24f
        pauseBtn.set(w - 110f, topY, w - 24f, topY + btnH)
        barricadeBtn.set(pauseBtn.left - 18f - btnW, topY, pauseBtn.left - 18f, topY + btnH)
        freezeBtn.set(barricadeBtn.left - 16f - btnW, topY, barricadeBtn.left - 16f, topY + btnH)
        boulderBtn.set(freezeBtn.left - 16f - btnW, topY, freezeBtn.left - 16f, topY + btnH)

        playBtn.set(w * 0.5f - 210f, h * 0.62f, w * 0.5f + 210f, h * 0.62f + 110f)
        resumeBtn.set(w * 0.5f - 190f, h * 0.42f, w * 0.5f + 190f, h * 0.42f + 95f)
        quitMenuBtn.set(w * 0.5f - 190f, h * 0.58f, w * 0.5f + 190f, h * 0.58f + 95f)

        val cardW = w * 0.20f
        val cardH = h * 0.36f
        val startX = w * 0.06f
        val gap = w * 0.025f
        val cardY = h * 0.30f

        shopRepairBtn.set(startX, cardY, startX + cardW, cardY + cardH)
        shopArmorBtn.set(startX + (cardW + gap), cardY, startX + (cardW + gap) + cardW, cardY + cardH)
        shopCooldownBtn.set(startX + 2 * (cardW + gap), cardY, startX + 2 * (cardW + gap) + cardW, cardY + cardH)
        shopStompBtn.set(startX + 3 * (cardW + gap), cardY, startX + 3 * (cardW + gap) + cardW, cardY + cardH)
        nextDayBtn.set(w * 0.5f - 220f, h * 0.76f, w * 0.5f + 220f, h * 0.76f + 100f)
    }

    override fun run() {
        var lastTime = System.nanoTime()
        while (isRunning) {
            val now = System.nanoTime()
            val dt = ((now - lastTime) / 1_000_000_000f).coerceAtMost(0.05f)
            lastTime = now

            engine.update(dt)
            render()
        }
    }

    private fun render() {
        val canvas: Canvas = holder.lockCanvas() ?: return
        try {
            canvas.save()
            if (engine.screenShakeTimer > 0f && engine.state == GameState.PLAYING) {
                val dx = (Random.nextFloat() - 0.5f) * 2f * engine.screenShakeIntensity
                val dy = (Random.nextFloat() - 0.5f) * 2f * engine.screenShakeIntensity
                canvas.translate(dx, dy)
            }

            drawEnvironment(canvas)
            drawBarricades(canvas)
            drawZombies(canvas)
            drawBoulders(canvas)
            drawParticlesAndText(canvas)

            canvas.restore()

            when (engine.state) {
                GameState.MENU -> drawMenuOverlay(canvas)
                GameState.PLAYING -> drawHud(canvas)
                GameState.PAUSED -> {
                    drawHud(canvas)
                    drawPauseOverlay(canvas)
                }
                GameState.SHOP -> drawShopOverlay(canvas)
                GameState.GAME_OVER -> drawGameOverOverlay(canvas)
            }
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun drawEnvironment(canvas: Canvas) {
        val skyColor = when (engine.day % 3) {
            1 -> Color.parseColor("#1D3557")
            2 -> Color.parseColor("#2B2D42")
            else -> Color.parseColor("#14213D")
        }
        canvas.drawColor(skyColor)

        // Moon
        paint.color = Color.parseColor("#F1FAEE")
        canvas.drawCircle(engine.screenWidth * 0.82f, engine.screenHeight * 0.22f, 52f, paint)

        // Distant hills
        paint.color = Color.parseColor("#1B4332")
        canvas.drawCircle(engine.screenWidth * 0.35f, engine.groundY + 60f, 260f, paint)
        canvas.drawCircle(engine.screenWidth * 0.72f, engine.groundY + 90f, 320f, paint)

        // Ground & Grass strip
        paint.color = Color.parseColor("#2D3A3A")
        canvas.drawRect(0f, engine.groundY, engine.screenWidth, engine.screenHeight, paint)
        paint.color = Color.parseColor("#40916C")
        canvas.drawRect(0f, engine.groundY, engine.screenWidth, engine.groundY + 18f, paint)

        // Survivor House
        val hx = engine.houseRightX
        val gy = engine.groundY
        paint.color = Color.parseColor("#7F4F24")
        canvas.drawRect(0f, gy - 290f, hx, gy, paint)

        // Roof
        val roofPath = Path().apply {
            moveTo(0f, gy - 355f)
            lineTo(hx + 28f, gy - 285f)
            lineTo(0f, gy - 285f)
            close()
        }
        paint.color = Color.parseColor("#582F0E")
        canvas.drawPath(roofPath, paint)

        // Boarded Window
        paint.color = Color.parseColor("#FFB703")
        canvas.drawRect(hx * 0.25f, gy - 220f, hx * 0.72f, gy - 145f, paint)
        paint.color = Color.parseColor("#4A2C2A")
        canvas.drawRect(hx * 0.20f, gy - 195f, hx * 0.78f, gy - 180f, paint)
        canvas.drawRect(hx * 0.20f, gy - 168f, hx * 0.78f, gy - 153f, paint)
    }

    private fun drawBarricades(canvas: Canvas) {
        for (b in engine.barricades) {
            paint.color = Color.parseColor("#DDA15E")
            canvas.drawRoundRect(b.x, b.y, b.x + b.width, b.y + b.height, 10f, 10f, paint)
            paint.color = Color.parseColor("#BC6C25")
            canvas.drawRect(b.x, b.y + 30f, b.x + b.width, b.y + 42f, paint)
            canvas.drawRect(b.x, b.y + 72f, b.x + b.width, b.y + 84f, paint)
        }
    }

    private fun drawZombies(canvas: Canvas) {
        for (z in engine.zombies) {
            val r = z.type.radius
            val isMuscular = z.type == ZombieType.MUSCULAR
            val frameBitmap = if (isMuscular) {
                spriteManager.getMuscularFrame(z.muscularClip, z.animFrame, z.facingLeft)
            } else {
                spriteManager.getFrame(z.animState, z.animFrame, z.facingLeft)
            }

            if (frameBitmap != null) {
                canvas.save()
                val cellPx = if (isMuscular) 512f else 384f
                val footBaselinePx = if (isMuscular) 468f else 346f
                val drawSize = cellPx * z.type.spriteScale
                val footOffsetFromCenter = (footBaselinePx - cellPx * 0.5f) * z.type.spriteScale
                val centerY = (z.y + r) - footOffsetFromCenter

                canvas.translate(z.x, centerY)
                if (z.rotation != 0f) {
                    canvas.rotate(z.rotation)
                }

                spriteManager.configurePaintForZombie(z)
                val halfSize = drawSize * 0.5f
                spriteDstRect.set(-halfSize, -halfSize, halfSize, halfSize)
                val src = if (isMuscular) muscularSrcRect else spriteSrcRect
                canvas.drawBitmap(frameBitmap, src, spriteDstRect, spriteManager.pixelPaint)
                canvas.restore()
            }

            // Health bar for damaged, Muscular, or Brute zombies (hidden during final death collapse)
            if (!z.isDying && (z.hp < z.type.maxHp || z.type == ZombieType.BRUTE || isMuscular)) {
                val barW = r * 1.4f
                val pct = (z.hp.toFloat() / z.type.maxHp).coerceIn(0f, 1f)
                val barY = if (z.isCrawling) z.y - r * 0.1f else z.y - r * 1.55f
                paint.color = Color.argb(185, 0, 0, 0)
                canvas.drawRect(z.x - barW * 0.5f, barY, z.x + barW * 0.5f, barY + 10f, paint)
                paint.color = Color.parseColor("#EF476F")
                canvas.drawRect(z.x - barW * 0.5f, barY, z.x - barW * 0.5f + barW * pct, barY + 10f, paint)
            }
        }
    }

    private fun drawBoulders(canvas: Canvas) {
        for (b in engine.boulders) {
            canvas.save()
            canvas.translate(b.x, b.y)
            canvas.rotate(b.rotation)
            paint.color = Color.parseColor("#6C757D")
            canvas.drawCircle(0f, 0f, b.radius, paint)
            paint.color = Color.parseColor("#495057")
            canvas.drawCircle(-16f, -14f, 14f, paint)
            canvas.drawCircle(18f, 12f, 11f, paint)
            canvas.restore()
        }
    }

    private fun drawParticlesAndText(canvas: Canvas) {
        for (p in engine.particles) {
            paint.color = p.color
            paint.alpha = p.alpha.toInt().coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.size, paint)
        }
        paint.alpha = 255

        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 32f
        for (t in engine.floatingTexts) {
            paint.color = t.color
            paint.alpha = t.alpha.toInt().coerceIn(0, 255)
            canvas.drawText(t.text, t.x, t.y, paint)
        }
        paint.alpha = 255
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawHud(canvas: Canvas) {
        paint.color = Color.argb(180, 20, 20, 20)
        canvas.drawRoundRect(24f, 24f, 344f, 66f, 12f, 12f, paint)
        val hpRatio = (engine.houseHp.toFloat() / engine.maxHouseHp).coerceIn(0f, 1f)
        paint.color = Color.parseColor("#E63946")
        canvas.drawRoundRect(28f, 28f, 28f + 312f * hpRatio, 62f, 10f, 10f, paint)

        paint.color = Color.WHITE
        paint.textSize = 26f
        canvas.drawText("HOUSE ${engine.houseHp}/${engine.maxHouseHp}", 42f, 54f, paint)

        paint.color = Color.argb(180, 20, 20, 20)
        canvas.drawRoundRect(24f, 76f, 344f, 104f, 10f, 10f, paint)
        paint.color = Color.parseColor("#06D6A0")
        canvas.drawRoundRect(28f, 80f, 28f + 312f * engine.waveProgress, 100f, 8f, 8f, paint)

        paint.color = Color.WHITE
        paint.textSize = 34f
        canvas.drawText("DAY ${engine.day}", 370f, 56f, paint)
        paint.color = Color.parseColor("#FFD166")
        paint.textSize = 28f
        canvas.drawText("COINS: ${saveManager.coins}   SCORE: ${engine.score}", 370f, 96f, paint)

        drawWeaponButton(canvas, boulderBtn, "BOULDER", Color.parseColor("#E07A5F"), engine.boulderCooldown, engine.boulderMaxCooldown)
        drawWeaponButton(canvas, freezeBtn, "FREEZE", Color.parseColor("#3D5A80"), engine.freezeCooldown, engine.freezeMaxCooldown)
        drawWeaponButton(canvas, barricadeBtn, "WALL", Color.parseColor("#BC6C25"), engine.barricadeCooldown, engine.barricadeMaxCooldown)

        paint.color = Color.argb(200, 40, 40, 40)
        canvas.drawRoundRect(pauseBtn, 14f, 14f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 32f
        canvas.drawText("II", pauseBtn.centerX(), pauseBtn.centerY() + 11f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawWeaponButton(
        canvas: Canvas,
        rect: RectF,
        label: String,
        activeColor: Int,
        cd: Float,
        maxCd: Float
    ) {
        val ready = cd <= 0f
        paint.color = if (ready) activeColor else Color.parseColor("#3A3A3A")
        canvas.drawRoundRect(rect, 16f, 16f, paint)

        if (!ready) {
            val pct = (1f - (cd / maxCd)).coerceIn(0f, 1f)
            paint.color = Color.argb(110, 255, 255, 255)
            canvas.drawRoundRect(rect.left, rect.top, rect.left + rect.width() * pct, rect.bottom, 16f, 16f, paint)
        }

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 24f
        val text = if (ready) label else String.format("%.1fs", cd)
        canvas.drawText(text, rect.centerX(), rect.centerY() + 9f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawMenuOverlay(canvas: Canvas) {
        paint.color = Color.argb(175, 10, 15, 25)
        canvas.drawRect(0f, 0f, engine.screenWidth, engine.screenHeight, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.parseColor("#8AC926")
        paint.textSize = 86f
        canvas.drawText("ZOMBIESMASH", engine.screenWidth * 0.5f, engine.screenHeight * 0.28f, paint)

        paint.color = Color.WHITE
        paint.textSize = 30f
        canvas.drawText(
            "FLING ZOMBIES INTO THE SKY  •  TAP TO STOMP  •  DEFEND THE HOUSE",
            engine.screenWidth * 0.5f,
            engine.screenHeight * 0.38f,
            paint
        )

        paint.color = Color.parseColor("#FFD166")
        paint.textSize = 28f
        canvas.drawText(
            "BEST DAY: ${saveManager.bestDay}   |   HIGH SCORE: ${saveManager.highScore}   |   COINS: ${saveManager.coins}",
            engine.screenWidth * 0.5f,
            engine.screenHeight * 0.48f,
            paint
        )

        paint.color = Color.parseColor("#E63946")
        canvas.drawRoundRect(playBtn, 22f, 22f, paint)
        paint.color = Color.WHITE
        paint.textSize = 42f
        canvas.drawText("PLAY", playBtn.centerX(), playBtn.centerY() + 14f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawPauseOverlay(canvas: Canvas) {
        paint.color = Color.argb(190, 0, 0, 0)
        canvas.drawRect(0f, 0f, engine.screenWidth, engine.screenHeight, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 64f
        canvas.drawText("PAUSED", engine.screenWidth * 0.5f, engine.screenHeight * 0.30f, paint)

        paint.color = Color.parseColor("#06D6A0")
        canvas.drawRoundRect(resumeBtn, 18f, 18f, paint)
        paint.color = Color.WHITE
        paint.textSize = 34f
        canvas.drawText("RESUME", resumeBtn.centerX(), resumeBtn.centerY() + 12f, paint)

        paint.color = Color.parseColor("#E63946")
        canvas.drawRoundRect(quitMenuBtn, 18f, 18f, paint)
        paint.color = Color.WHITE
        paint.textSize = 34f
        canvas.drawText("MAIN MENU", quitMenuBtn.centerX(), quitMenuBtn.centerY() + 12f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawShopOverlay(canvas: Canvas) {
        paint.color = Color.argb(215, 18, 24, 38)
        canvas.drawRect(0f, 0f, engine.screenWidth, engine.screenHeight, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.parseColor("#06D6A0")
        paint.textSize = 54f
        canvas.drawText("DAY ${engine.day} SURVIVED!", engine.screenWidth * 0.5f, engine.screenHeight * 0.14f, paint)

        paint.color = Color.parseColor("#FFD166")
        paint.textSize = 32f
        canvas.drawText(
            "AVAILABLE COINS: ${saveManager.coins}   |   HOUSE HP: ${engine.houseHp}/${engine.maxHouseHp}",
            engine.screenWidth * 0.5f,
            engine.screenHeight * 0.22f,
            paint
        )

        val repairCost = 30
        val armorCost = saveManager.houseArmorLevel * 60
        val cdCost = saveManager.weaponCooldownLevel * 65
        val stompCost = saveManager.stompDamageLevel * 55

        drawShopCard(canvas, shopRepairBtn, "REPAIR HOUSE", "+40 HP", "$repairCost COINS", saveManager.coins >= repairCost && engine.houseHp < engine.maxHouseHp)
        drawShopCard(canvas, shopArmorBtn, "HOUSE ARMOR", "LVL ${saveManager.houseArmorLevel}", "$armorCost COINS", saveManager.coins >= armorCost)
        drawShopCard(canvas, shopCooldownBtn, "FAST RELOAD", "LVL ${saveManager.weaponCooldownLevel}", "$cdCost COINS", saveManager.coins >= cdCost)
        drawShopCard(canvas, shopStompBtn, "STOMP POWER", "LVL ${saveManager.stompDamageLevel}", "$stompCost COINS", saveManager.coins >= stompCost)

        paint.color = Color.parseColor("#E63946")
        canvas.drawRoundRect(nextDayBtn, 20f, 20f, paint)
        paint.color = Color.WHITE
        paint.textSize = 36f
        canvas.drawText("START DAY ${engine.day + 1}", nextDayBtn.centerX(), nextDayBtn.centerY() + 12f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawShopCard(canvas: Canvas, rect: RectF, title: String, subtitle: String, costText: String, canAfford: Boolean) {
        paint.color = if (canAfford) Color.parseColor("#2B3A55") else Color.parseColor("#252525")
        canvas.drawRoundRect(rect, 18f, 18f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = 26f
        canvas.drawText(title, rect.centerX(), rect.top + rect.height() * 0.28f, paint)

        paint.color = Color.parseColor("#8AC926")
        paint.textSize = 24f
        canvas.drawText(subtitle, rect.centerX(), rect.top + rect.height() * 0.52f, paint)

        paint.color = if (canAfford) Color.parseColor("#FFD166") else Color.GRAY
        paint.textSize = 26f
        canvas.drawText(costText, rect.centerX(), rect.top + rect.height() * 0.80f, paint)
    }

    private fun drawGameOverOverlay(canvas: Canvas) {
        paint.color = Color.argb(210, 30, 0, 0)
        canvas.drawRect(0f, 0f, engine.screenWidth, engine.screenHeight, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.parseColor("#FF5252")
        paint.textSize = 72f
        canvas.drawText("HOUSE OVERRUN!", engine.screenWidth * 0.5f, engine.screenHeight * 0.34f, paint)

        paint.color = Color.WHITE
        paint.textSize = 34f
        canvas.drawText(
            "SURVIVED UNTIL DAY ${engine.day}   •   FINAL SCORE: ${engine.score}",
            engine.screenWidth * 0.5f,
            engine.screenHeight * 0.46f,
            paint
        )

        paint.color = Color.parseColor("#E63946")
        canvas.drawRoundRect(playBtn, 20f, 20f, paint)
        paint.color = Color.WHITE
        paint.textSize = 38f
        canvas.drawText("TRY AGAIN", playBtn.centerX(), playBtn.centerY() + 13f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val actionIndex = event.actionIndex
        val pointerId = event.getPointerId(actionIndex)
        val x = event.getX(actionIndex)
        val y = event.getY(actionIndex)
        val now = System.nanoTime()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                handleTouchDown(pointerId, x, y)
                lastMoveTime = now
            }
            MotionEvent.ACTION_MOVE -> {
                val dt = (now - lastMoveTime) / 1_000_000_000f
                for (i in 0 until event.pointerCount) {
                    engine.onPointerMove(event.getPointerId(i), event.getX(i), event.getY(i), dt)
                }
                lastMoveTime = now
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                engine.onPointerUp(pointerId, x, y)
            }
        }
        return true
    }

    private fun handleTouchDown(pointerId: Int, x: Float, y: Float) {
        when (engine.state) {
            GameState.MENU, GameState.GAME_OVER -> {
                if (playBtn.contains(x, y)) {
                    engine.startNewRun()
                }
            }
            GameState.PAUSED -> {
                when {
                    resumeBtn.contains(x, y) -> {
                        engine.state = GameState.PLAYING
                        sfx.startMusic()
                    }
                    quitMenuBtn.contains(x, y) -> {
                        engine.state = GameState.MENU
                    }
                }
            }
            GameState.SHOP -> {
                handleShopTouch(x, y)
            }
            GameState.PLAYING -> {
                when {
                    pauseBtn.contains(x, y) -> {
                        sfx.pauseMusic()
                        engine.state = GameState.PAUSED
                    }
                    boulderBtn.contains(x, y) -> engine.activateWeapon(SpecialWeapon.BOULDER)
                    freezeBtn.contains(x, y) -> engine.activateWeapon(SpecialWeapon.FREEZE)
                    barricadeBtn.contains(x, y) -> engine.activateWeapon(SpecialWeapon.BARRICADE)
                    else -> engine.onPointerDown(pointerId, x, y)
                }
            }
        }
    }

    private fun handleShopTouch(x: Float, y: Float) {
        val repairCost = 30
        val armorCost = saveManager.houseArmorLevel * 60
        val cdCost = saveManager.weaponCooldownLevel * 65
        val stompCost = saveManager.stompDamageLevel * 55

        when {
            shopRepairBtn.contains(x, y) && saveManager.coins >= repairCost && engine.houseHp < engine.maxHouseHp -> {
                saveManager.coins -= repairCost
                engine.houseHp = minOf(engine.maxHouseHp, engine.houseHp + 40)
                sfx.playUpgrade()
            }
            shopArmorBtn.contains(x, y) && saveManager.coins >= armorCost -> {
                saveManager.coins -= armorCost
                saveManager.houseArmorLevel++
                engine.maxHouseHp = 100 + (saveManager.houseArmorLevel - 1) * 35
                engine.houseHp = minOf(engine.maxHouseHp, engine.houseHp + 35)
                sfx.playUpgrade()
            }
            shopCooldownBtn.contains(x, y) && saveManager.coins >= cdCost -> {
                saveManager.coins -= cdCost
                saveManager.weaponCooldownLevel++
                sfx.playUpgrade()
            }
            shopStompBtn.contains(x, y) && saveManager.coins >= stompCost -> {
                saveManager.coins -= stompCost
                saveManager.stompDamageLevel++
                sfx.playUpgrade()
            }
            nextDayBtn.contains(x, y) -> {
                engine.startNextDay()
            }
        }
    }

    fun destroy() {
        pauseGame()
        spriteManager.release()
        sfx.release()
    }
}
