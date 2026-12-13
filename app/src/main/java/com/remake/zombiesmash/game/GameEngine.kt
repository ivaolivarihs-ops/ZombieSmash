package com.remake.zombiesmash.game

import android.graphics.Color
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class GameEngine(private val saveManager: SaveManager, private val sfx: SoundEffects) {

    var screenWidth = 1920f
    var screenHeight = 1080f
    val groundY get() = screenHeight * 0.84f
    val houseRightX get() = screenWidth * 0.17f

    var state = GameState.MENU
    var day = 1
    var score = 0
    var houseHp = 100
    var maxHouseHp = 100

    val zombies = mutableListOf<Zombie>()
    val boulders = mutableListOf<Boulder>()
    val barricades = mutableListOf<Barricade>()
    val particles = mutableListOf<Particle>()
    val floatingTexts = mutableListOf<FloatingText>()

    var boulderCooldown = 0f
    var freezeCooldown = 0f
    var barricadeCooldown = 0f

    val boulderMaxCooldown get() = max(5f, 12f - (saveManager.weaponCooldownLevel - 1) * 1.2f)
    val freezeMaxCooldown get() = max(7f, 15f - (saveManager.weaponCooldownLevel - 1) * 1.4f)
    val barricadeMaxCooldown get() = max(6f, 14f - (saveManager.weaponCooldownLevel - 1) * 1.3f)

    var screenShakeTimer = 0f
    var screenShakeIntensity = 0f

    private var nextId = 1L
    private var spawnTimer = 0f
    private var zombiesRemainingToSpawn = 0
    private var totalZombiesInDay = 1

    private data class PointerDrag(
        val zombieId: Long,
        var lastX: Float,
        var lastY: Float,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var downX: Float,
        var downY: Float,
        var downTimeMs: Long
    )
    private val activeDrags = mutableMapOf<Int, PointerDrag>()

    private val gravity = 1750f

    fun startNewRun() {
        day = 1
        score = 0
        maxHouseHp = 100 + (saveManager.houseArmorLevel - 1) * 35
        houseHp = maxHouseHp
        boulderCooldown = 0f
        freezeCooldown = 0f
        barricadeCooldown = 0f
        barricades.clear()
        boulders.clear()
        zombies.clear()
        particles.clear()
        floatingTexts.clear()
        activeDrags.clear()
        setupDayWave(day)
        state = GameState.PLAYING
        sfx.startMusic()
    }

    fun startNextDay() {
        day++
        if (day > saveManager.bestDay) {
            saveManager.bestDay = day
        }
        maxHouseHp = 100 + (saveManager.houseArmorLevel - 1) * 35
        houseHp = min(maxHouseHp, houseHp + 15)
        boulders.clear()
        activeDrags.clear()
        setupDayWave(day)
        state = GameState.PLAYING
    }

    private fun setupDayWave(currentDay: Int) {
        totalZombiesInDay = 7 + (currentDay * 4)
        zombiesRemainingToSpawn = totalZombiesInDay
        spawnTimer = 0.8f
    }

    val waveProgress: Float
        get() {
            if (totalZombiesInDay <= 0) return 1f
            val cleared = totalZombiesInDay - zombiesRemainingToSpawn - zombies.size
            return (cleared.toFloat() / totalZombiesInDay.toFloat()).coerceIn(0f, 1f)
        }

    fun update(dt: Float) {
        if (state != GameState.PLAYING) return

        if (boulderCooldown > 0f) boulderCooldown = max(0f, boulderCooldown - dt)
        if (freezeCooldown > 0f) freezeCooldown = max(0f, freezeCooldown - dt)
        if (barricadeCooldown > 0f) barricadeCooldown = max(0f, barricadeCooldown - dt)
        if (screenShakeTimer > 0f) screenShakeTimer = max(0f, screenShakeTimer - dt)

        if (zombiesRemainingToSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnZombie()
                zombiesRemainingToSpawn--
                spawnTimer = max(0.55f, 2.1f - (day * 0.14f))
            }
        } else if (zombies.isEmpty()) {
            val dayBonus = day * 25
            saveManager.coins += dayBonus
            if (score > saveManager.highScore) saveManager.highScore = score
            if (day > saveManager.bestDay) saveManager.bestDay = day
            sfx.playUpgrade()
            state = GameState.SHOP
            return
        }

        updateBoulders(dt)
        updateZombies(dt)
        updateEffects(dt)
    }

    private fun updateBoulders(dt: Float) {
        val iter = boulders.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            b.lifeTimer -= dt
            b.vy += gravity * dt
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.rotation += (b.vx * 0.35f) * dt

            if (b.y >= groundY - b.radius) {
                b.y = groundY - b.radius
                b.vy = -abs(b.vy) * 0.35f
            }

            for (z in zombies) {
                if (!z.isDying && hypot(z.x - b.x, z.y - b.y) <= z.type.radius + b.radius) {
                    if (z.hitFlashTimer <= 0f) {
                        z.bumpTimer = 0.75f
                        z.isFlyingBackDeath = true
                        damageZombie(z, 180, launchVx = 550f, launchVy = -650f)
                        triggerShake(0.18f, 14f)
                    }
                }
            }

            if (b.x > screenWidth + b.radius * 2 || b.lifeTimer <= 0f) {
                iter.remove()
            }
        }
    }

    private fun updateZombies(dt: Float) {
        val iterator = zombies.iterator()
        while (iterator.hasNext()) {
            val z = iterator.next()
            if (z.hitFlashTimer > 0f) z.hitFlashTimer = max(0f, z.hitFlashTimer - dt)
            if (z.frozenTimer > 0f) z.frozenTimer = max(0f, z.frozenTimer - dt)
            if (z.bumpTimer > 0f) z.bumpTimer = max(0f, z.bumpTimer - dt)
            if (z.standUpTimer > 0f) z.standUpTimer = max(0f, z.standUpTimer - dt)

            val isMuscular = z.type == ZombieType.MUSCULAR

            if (z.isDying) {
                z.deathTimer += dt
                if (isMuscular) {
                    z.setMuscularClip(
                        if (z.isFlyingBackDeath) MuscularClip.FLYING_BACK_DEATH else MuscularClip.DYING
                    )
                    advanceMuscularAnimation(z, dt)
                } else {
                    z.setAnimation(ZombieAnimState.DYING_CRAWLING)
                    advanceZombieAnimation(z, dt)
                }
                val maxDeathDuration = if (isMuscular) 0.90f else 0.72f
                if (z.deathTimer >= maxDeathDuration) {
                    score += z.type.scoreValue
                    saveManager.coins += z.type.coinValue
                    spawnSplatter(z.x, z.y, 18, Color.parseColor("#B71C1C"))
                    floatingTexts.add(
                        FloatingText("+${z.type.coinValue}c", z.x, z.y - z.type.radius, color = Color.parseColor("#FFD54F"))
                    )
                    iterator.remove()
                }
                continue
            }

            val speedMult = if (z.isFrozen) 0.3f else 1.0f

            if (z.isGrabbed) {
                if (isMuscular) {
                    z.setMuscularClip(MuscularClip.LIFT_DRAG)
                    advanceMuscularAnimation(z, dt)
                } else {
                    val heightAboveGround = (groundY - z.type.radius) - z.y
                    if (heightAboveGround > 55f) {
                        z.setAnimation(ZombieAnimState.MID_AIR_DRAGGING)
                    } else {
                        z.setAnimation(ZombieAnimState.GETTING_DRAGGED)
                    }
                    advanceZombieAnimation(z, dt)
                }
                continue
            }

            if (z.isAirborne) {
                z.vy += gravity * dt
                z.x += z.vx * dt
                z.y += z.vy * dt
                if (!isMuscular) {
                    z.rotation += z.angularVelocity * dt
                }

                if (abs(z.vx) > 40f) {
                    z.facingLeft = z.vx < 0f
                }

                if (z.x > screenWidth - z.type.radius) {
                    z.x = screenWidth - z.type.radius
                    z.vx = -abs(z.vx) * 0.65f
                    z.facingLeft = true
                    z.bumpTimer = 0.75f
                    damageZombie(z, 25, 0f, 0f)
                }

                if (z.x < houseRightX + z.type.radius) {
                    z.x = houseRightX + z.type.radius
                    z.vx = abs(z.vx) * 0.55f
                    z.facingLeft = false
                    z.bumpTimer = 0.75f
                    damageZombie(z, 30, 0f, 0f)
                }

                for (other in zombies) {
                    if (other.id != z.id && !other.isGrabbed && !other.isDying) {
                        val dist = hypot(other.x - z.x, other.y - z.y)
                        val minDist = z.type.radius + other.type.radius
                        if (dist < minDist && abs(z.vx) + abs(z.vy) > 450f && other.hitFlashTimer <= 0f) {
                            z.bumpTimer = 0.65f
                            other.bumpTimer = 0.75f
                            if (other.type == ZombieType.MUSCULAR) {
                                other.setMuscularClip(MuscularClip.STUMBLING, forceRestart = true)
                            } else {
                                other.setAnimation(ZombieAnimState.BUMP, forceRestart = true)
                            }
                            damageZombie(other, 45, launchVx = z.vx * 0.4f, launchVy = -340f)
                        }
                    }
                }

                if (isMuscular) {
                    z.setMuscularClip(MuscularClip.LIFT_DRAG)
                } else if (z.bumpTimer > 0f) {
                    z.setAnimation(ZombieAnimState.BUMP)
                } else {
                    z.setAnimation(ZombieAnimState.MID_AIR_DRAGGING)
                }

                if (z.y >= groundY - z.type.radius) {
                    val impactSpeed = abs(z.vy)
                    val horizontalLaunch = abs(z.vx)
                    z.y = groundY - z.type.radius
                    z.isAirborne = false
                    z.vy = 0f
                    z.vx = if (z.isCrawling) -z.type.speed * 0.55f else -z.type.speed
                    z.facingLeft = true
                    z.rotation = 0f
                    z.angularVelocity = 0f

                    if (impactSpeed > 420f) {
                        val freezeMult = if (z.isFrozen) 1.75f else 1.0f
                        val slamDamage = ((impactSpeed - 380f) * 0.22f * freezeMult).toInt()
                        if (isMuscular) {
                            if (impactSpeed > 780f || horizontalLaunch > 680f) {
                                z.isFlyingBackDeath = true
                                z.standUpTimer = 1.15f
                                z.setMuscularClip(MuscularClip.STAND_UP, forceRestart = true)
                            } else {
                                z.bumpTimer = 0.85f
                                z.setMuscularClip(MuscularClip.STUMBLING, forceRestart = true)
                            }
                        } else {
                            z.bumpTimer = 0.45f
                            z.setAnimation(ZombieAnimState.BUMP, forceRestart = true)
                        }
                        damageZombie(z, slamDamage, 0f, 0f)
                        if (slamDamage >= 80) triggerShake(0.15f, 12f)
                    }
                }
            } else {
                z.facingLeft = true

                // Muscular Zombie recovering from knockdown via Stand Up clip
                if (isMuscular && z.standUpTimer > 0f) {
                    z.setMuscularClip(MuscularClip.STAND_UP)
                    advanceMuscularAnimation(z, dt * speedMult)
                    continue
                }

                val blockingBarricade = barricades.firstOrNull {
                    it.hp > 0 && abs(z.x - (it.x + it.width * 0.5f)) <= z.type.radius + it.width * 0.5f
                }

                if (blockingBarricade != null) {
                    if (isMuscular) {
                        when {
                            z.bumpTimer > 0f -> z.setMuscularClip(MuscularClip.STUMBLING)
                            z.isCrawling -> z.setMuscularClip(MuscularClip.CRAWL)
                            else -> z.setMuscularClip(MuscularClip.RUNNING)
                        }
                        z.attackCooldown -= dt * speedMult
                        if (z.attackCooldown <= 0f) {
                            z.attackCooldown = 0.85f
                            blockingBarricade.hp -= z.type.damagePerHit
                            spawnSplatter(blockingBarricade.x + 25f, groundY - 50f, 6, Color.parseColor("#D4A373"))
                            if (blockingBarricade.hp <= 0) {
                                barricades.remove(blockingBarricade)
                            }
                        }
                    } else {
                        if (z.bumpTimer > 0f) {
                            z.setAnimation(ZombieAnimState.BUMP)
                        } else if (z.isCrawling) {
                            z.setAnimation(ZombieAnimState.DYING_CRAWLING)
                        } else {
                            z.setAnimation(ZombieAnimState.ATTACKING)
                        }

                        z.attackCooldown -= dt * speedMult
                        if (z.animState == ZombieAnimState.ATTACKING && z.animFrame == 4 && !z.attackStrikeDealt) {
                            z.attackStrikeDealt = true
                            blockingBarricade.hp -= z.type.damagePerHit
                            spawnSplatter(blockingBarricade.x + 25f, groundY - 50f, 6, Color.parseColor("#D4A373"))
                            if (blockingBarricade.hp <= 0) {
                                barricades.remove(blockingBarricade)
                            }
                        } else if (z.animFrame < 4) {
                            z.attackStrikeDealt = false
                        }
                    }
                } else if (z.x - z.type.radius > houseRightX) {
                    val moveSpeed = (if (z.isCrawling) z.type.speed * 0.55f else z.type.speed) * speedMult
                    if (isMuscular) {
                        when {
                            z.bumpTimer > 0f -> {
                                z.setMuscularClip(MuscularClip.STUMBLING)
                                z.x -= moveSpeed * 0.25f * dt
                            }
                            z.isCrawling -> {
                                z.setMuscularClip(MuscularClip.CRAWL)
                                z.x -= moveSpeed * dt
                            }
                            else -> {
                                z.setMuscularClip(MuscularClip.RUNNING)
                                z.x -= moveSpeed * dt
                            }
                        }
                    } else {
                        if (z.bumpTimer > 0f) {
                            z.setAnimation(ZombieAnimState.BUMP)
                        } else if (z.isCrawling) {
                            z.setAnimation(ZombieAnimState.DYING_CRAWLING)
                            z.x -= moveSpeed * dt
                        } else if (moveSpeed > 5f) {
                            z.setAnimation(ZombieAnimState.WALKING)
                            z.x -= moveSpeed * dt
                        } else {
                            z.setAnimation(ZombieAnimState.IDLE)
                        }
                    }
                } else {
                    z.x = houseRightX + z.type.radius
                    if (isMuscular) {
                        when {
                            z.bumpTimer > 0f -> z.setMuscularClip(MuscularClip.STUMBLING)
                            z.isCrawling -> z.setMuscularClip(MuscularClip.CRAWL)
                            else -> z.setMuscularClip(MuscularClip.RUNNING)
                        }
                        z.attackCooldown -= dt * speedMult
                        if (z.attackCooldown <= 0f) {
                            z.attackCooldown = 0.90f
                            applyHouseDamage(if (z.isCrawling) max(1, z.type.damagePerHit / 2) else z.type.damagePerHit)
                        }
                    } else {
                        if (z.bumpTimer > 0f) {
                            z.setAnimation(ZombieAnimState.BUMP)
                        } else if (z.isCrawling) {
                            z.setAnimation(ZombieAnimState.DYING_CRAWLING)
                        } else {
                            z.setAnimation(ZombieAnimState.ATTACKING)
                        }

                        if (z.animState == ZombieAnimState.ATTACKING) {
                            if (z.animFrame == 4 && !z.attackStrikeDealt) {
                                z.attackStrikeDealt = true
                                applyHouseDamage(z.type.damagePerHit)
                            } else if (z.animFrame < 4) {
                                z.attackStrikeDealt = false
                            }
                        } else {
                            z.attackCooldown -= dt * speedMult
                            if (z.attackCooldown <= 0f) {
                                z.attackCooldown = 1.2f
                                applyHouseDamage(max(1, z.type.damagePerHit / 2))
                            }
                        }
                    }

                    if (houseHp <= 0) {
                        if (score > saveManager.highScore) saveManager.highScore = score
                        if (day > saveManager.bestDay) saveManager.bestDay = day
                        state = GameState.GAME_OVER
                        return
                    }
                }
            }

            if (z.hp > 0 && !z.isCrawling && z.hp <= (z.type.maxHp * 0.35f).toInt()) {
                z.isCrawling = true
                if (isMuscular) {
                    z.setMuscularClip(MuscularClip.CRAWL, forceRestart = true)
                } else {
                    z.setAnimation(ZombieAnimState.DYING_CRAWLING, forceRestart = true)
                }
            }

            if (z.hp <= 0 && !z.isDying) {
                z.isDying = true
                z.isAirborne = false
                z.grabbedByPointerId = -1
                z.rotation = 0f
                z.y = groundY - z.type.radius
                z.deathTimer = 0f
                if (isMuscular) {
                    z.setMuscularClip(
                        if (z.isFlyingBackDeath) MuscularClip.FLYING_BACK_DEATH else MuscularClip.DYING,
                        forceRestart = true
                    )
                } else {
                    z.setAnimation(ZombieAnimState.DYING_CRAWLING, forceRestart = true)
                }
                sfx.playSmash()
                activeDrags.entries.removeIf { it.value.zombieId == z.id }
            }

            val animDt = dt * (if (z.isFrozen) 0.45f else 1f)
            if (isMuscular) {
                advanceMuscularAnimation(z, animDt)
            } else {
                advanceZombieAnimation(z, animDt)
            }
        }
    }

    private fun advanceMuscularAnimation(z: Zombie, dt: Float) {
        val clip = z.muscularClip
        val totalFrames = when (clip) {
            MuscularClip.RUNNING -> 12
            MuscularClip.STUMBLING -> 14
            MuscularClip.FLYING_BACK_DEATH -> 14
            MuscularClip.DYING -> 14
            MuscularClip.CRAWL -> 12
            MuscularClip.STAND_UP -> 16
            MuscularClip.LIFT_DRAG -> 2
        }
        z.animTime += dt
        val rawIndex = (z.animTime * clip.fps).toInt()
        z.animFrame = if (clip.loop) {
            rawIndex % totalFrames
        } else {
            min(totalFrames - 1, rawIndex)
        }
    }

    private fun advanceZombieAnimation(z: Zombie, dt: Float) {
        val state = z.animState
        val totalFrames = 8
        if (state == ZombieAnimState.IDLE) {
            z.animFrame = 0
            return
        }

        z.animTime += dt
        val frameDuration = 1f / state.fps
        val rawIndex = (z.animTime / frameDuration).toInt()

        z.animFrame = when {
            state == ZombieAnimState.DYING_CRAWLING && !z.isDying -> {
                if (rawIndex < 4) rawIndex else 4 + ((rawIndex - 4) % 4)
            }
            state == ZombieAnimState.DYING_CRAWLING && z.isDying -> {
                min(totalFrames - 1, rawIndex)
            }
            state.loop -> rawIndex % totalFrames
            else -> min(totalFrames - 1, rawIndex)
        }
    }

    private fun applyHouseDamage(dmg: Int) {
        houseHp = max(0, houseHp - dmg)
        sfx.playHouseHit()
        triggerShake(0.12f, 9f)
        floatingTexts.add(
            FloatingText("-$dmg", houseRightX, groundY - 220f, color = Color.parseColor("#FF5252"))
        )
    }

    private fun damageZombie(z: Zombie, amount: Int, launchVx: Float, launchVy: Float) {
        if (amount <= 0 || z.isDying) return
        z.hp -= amount
        z.hitFlashTimer = 0.16f
        if (launchVy != 0f) {
            z.isAirborne = true
            z.vx = launchVx
            z.vy = launchVy
            z.facingLeft = launchVx < 0f
            z.angularVelocity = launchVx * 0.25f
        }
        spawnSplatter(z.x, z.y, 8, Color.parseColor("#C62828"))
        floatingTexts.add(
            FloatingText("-$amount", z.x, z.y - z.type.radius - 10f, color = Color.WHITE)
        )
    }

    private fun updateEffects(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.vy += gravity * 0.55f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.alpha -= 420f * dt
            if (p.alpha <= 0f) pIter.remove()
        }

        val tIter = floatingTexts.iterator()
        while (tIter.hasNext()) {
            val t = tIter.next()
            t.y += t.vy * dt
            t.alpha -= 240f * dt
            if (t.alpha <= 0f) tIter.remove()
        }
    }

    private fun spawnZombie() {
        val roll = Random.nextFloat()
        val type = when {
            day >= 3 && roll < 0.20f -> ZombieType.BRUTE
            day >= 2 && roll < 0.45f -> ZombieType.MUSCULAR
            day >= 2 && roll < 0.68f -> ZombieType.RUNNER
            else -> ZombieType.WALKER
        }
        zombies.add(
            Zombie(
                id = nextId++,
                type = type,
                x = screenWidth + type.radius,
                y = groundY - type.radius
            )
        )
    }

    fun onPointerDown(pointerId: Int, x: Float, y: Float) {
        if (state != GameState.PLAYING) return

        val target = zombies.asReversed().firstOrNull {
            !it.isGrabbed && !it.isDying && hypot(it.x - x, it.y - y) <= it.type.radius * 1.55f
        }
        if (target != null) {
            target.grabbedByPointerId = pointerId
            target.isAirborne = true
            target.vx = 0f
            target.vy = 0f
            target.rotation = 0f
            target.isFlyingBackDeath = false
            if (target.type == ZombieType.MUSCULAR) {
                target.setMuscularClip(MuscularClip.LIFT_DRAG, forceRestart = true)
            } else {
                target.setAnimation(ZombieAnimState.GETTING_DRAGGED, forceRestart = true)
            }
            activeDrags[pointerId] = PointerDrag(
                zombieId = target.id,
                lastX = x,
                lastY = y,
                downX = x,
                downY = y,
                downTimeMs = System.currentTimeMillis()
            )
        }
    }

    fun onPointerMove(pointerId: Int, x: Float, y: Float, dt: Float) {
        val drag = activeDrags[pointerId] ?: return
        val z = zombies.firstOrNull { it.id == drag.zombieId } ?: return
        val safeDt = max(dt, 0.008f)
        drag.vx = (x - drag.lastX) / safeDt
        drag.vy = (y - drag.lastY) / safeDt
        drag.lastX = x
        drag.lastY = y

        if (abs(drag.vx) > 60f) {
            z.facingLeft = drag.vx < 0f
        }

        z.x = x.coerceIn(houseRightX + z.type.radius, screenWidth - z.type.radius)
        z.y = min(y, groundY - z.type.radius)
    }

    fun onPointerUp(pointerId: Int, x: Float, y: Float) {
        val drag = activeDrags.remove(pointerId) ?: return
        val z = zombies.firstOrNull { it.id == drag.zombieId } ?: return

        z.grabbedByPointerId = -1
        val elapsedMs = System.currentTimeMillis() - drag.downTimeMs
        val moveDist = hypot(x - drag.downX, y - drag.downY)

        if (elapsedMs < 190L && moveDist < 32f) {
            val stompDmg = 45 + (saveManager.stompDamageLevel - 1) * 20
            z.y = groundY - z.type.radius
            z.isAirborne = false
            if (z.type == ZombieType.MUSCULAR) {
                z.bumpTimer = 0.75f
                z.setMuscularClip(MuscularClip.STUMBLING, forceRestart = true)
            } else {
                z.bumpTimer = 0.35f
                z.setAnimation(ZombieAnimState.BUMP, forceRestart = true)
            }
            damageZombie(z, stompDmg, 0f, 0f)
            sfx.playSmash()
        } else {
            z.isAirborne = true
            z.vx = drag.vx.coerceIn(-3000f, 3000f)
            z.vy = drag.vy.coerceIn(-3000f, 3000f)
            z.facingLeft = z.vx < 0f
            z.angularVelocity = z.vx * 0.22f
            if (z.type == ZombieType.MUSCULAR) {
                if (abs(z.vx) > 750f || abs(z.vy) > 750f) {
                    z.isFlyingBackDeath = true
                }
                z.setMuscularClip(MuscularClip.LIFT_DRAG, forceRestart = true)
            } else {
                z.setAnimation(ZombieAnimState.MID_AIR_DRAGGING, forceRestart = true)
            }
        }
    }

    fun activateWeapon(weapon: SpecialWeapon): Boolean {
        if (state != GameState.PLAYING) return false
        return when (weapon) {
            SpecialWeapon.BOULDER -> {
                if (boulderCooldown > 0f) return false
                boulderCooldown = boulderMaxCooldown
                boulders.add(
                    Boulder(
                        x = houseRightX + 60f,
                        y = groundY - 220f,
                        vx = 680f,
                        vy = 150f
                    )
                )
                triggerShake(0.2f, 12f)
                true
            }
            SpecialWeapon.FREEZE -> {
                if (freezeCooldown > 0f) return false
                freezeCooldown = freezeMaxCooldown
                zombies.forEach { it.frozenTimer = 6.5f }
                sfx.playFreeze()
                spawnSplatter(screenWidth * 0.55f, groundY - 120f, 40, Color.parseColor("#80DEEA"))
                true
            }
            SpecialWeapon.BARRICADE -> {
                if (barricadeCooldown > 0f) return false
                barricadeCooldown = barricadeMaxCooldown
                val hp = 180 + (saveManager.houseArmorLevel - 1) * 60
                barricades.clear()
                barricades.add(
                    Barricade(
                        x = houseRightX + 95f,
                        y = groundY - 110f,
                        hp = hp,
                        maxHp = hp
                    )
                )
                sfx.playUpgrade()
                true
            }
        }
    }

    fun triggerShake(duration: Float, intensity: Float) {
        screenShakeTimer = max(screenShakeTimer, duration)
        screenShakeIntensity = max(screenShakeIntensity, intensity)
    }

    private fun spawnSplatter(x: Float, y: Float, count: Int, color: Int) {
        repeat(count) {
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = Random.nextFloat() * 760f - 380f,
                    vy = Random.nextFloat() * -720f - 80f,
                    color = color,
                    size = Random.nextFloat() * 10f + 4f
                )
            )
        }
    }
}
