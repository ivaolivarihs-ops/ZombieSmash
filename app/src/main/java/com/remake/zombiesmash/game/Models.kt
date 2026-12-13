package com.remake.zombiesmash.game

import android.graphics.Color

enum class GameState {
    MENU,
    PLAYING,
    PAUSED,
    SHOP,
    GAME_OVER
}

enum class ZombieType(
    val label: String,
    val maxHp: Int,
    val speed: Float,
    val radius: Float,
    val spriteScale: Float,
    val bodyColor: Int,
    val shirtColor: Int,
    val scoreValue: Int,
    val coinValue: Int,
    val damagePerHit: Int
) {
    WALKER(
        label = "Walker",
        maxHp = 100,
        speed = 95f,
        radius = 48f,
        spriteScale = 0.56f,
        bodyColor = Color.parseColor("#7CB342"),
        shirtColor = Color.parseColor("#455A64"),
        scoreValue = 15,
        coinValue = 5,
        damagePerHit = 6
    ),
    RUNNER(
        label = "Runner",
        maxHp = 80,
        speed = 190f,
        radius = 44f,
        spriteScale = 0.50f,
        bodyColor = Color.parseColor("#9CCC65"),
        shirtColor = Color.parseColor("#D84315"),
        scoreValue = 25,
        coinValue = 8,
        damagePerHit = 5
    ),
    BRUTE(
        label = "Brute",
        maxHp = 320,
        speed = 55f,
        radius = 68f,
        spriteScale = 0.78f,
        bodyColor = Color.parseColor("#558B2F"),
        shirtColor = Color.parseColor("#3E2723"),
        scoreValue = 75,
        coinValue = 20,
        damagePerHit = 16
    )
}

data class Zombie(
    val id: Long,
    val type: ZombieType,
    var x: Float,
    var y: Float,
    var vx: Float = -type.speed,
    var vy: Float = 0f,
    var hp: Int = type.maxHp,
    var grabbedByPointerId: Int = -1,
    var isAirborne: Boolean = false,
    var rotation: Float = 0f,
    var angularVelocity: Float = 0f,
    var facingLeft: Boolean = true,
    var animState: ZombieAnimState = ZombieAnimState.WALKING,
    var animTime: Float = 0f,
    var animFrame: Int = 0,
    var bumpTimer: Float = 0f,
    var attackCooldown: Float = 0f,
    var attackStrikeDealt: Boolean = false,
    var frozenTimer: Float = 0f,
    var hitFlashTimer: Float = 0f,
    var isCrawling: Boolean = false,
    var isDying: Boolean = false,
    var deathTimer: Float = 0f
) {
    val isGrabbed: Boolean get() = grabbedByPointerId != -1
    val isFrozen: Boolean get() = frozenTimer > 0f

    fun setAnimation(newState: ZombieAnimState, forceRestart: Boolean = false) {
        if (animState != newState || forceRestart) {
            animState = newState
            animTime = 0f
            animFrame = 0
        }
    }
}

data class Boulder(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float = 56f,
    var rotation: Float = 0f,
    var lifeTimer: Float = 5.5f
)

data class Barricade(
    var x: Float,
    var y: Float,
    var hp: Int = 180,
    val maxHp: Int = 180,
    val width: Float = 54f,
    val height: Float = 110f
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var alpha: Float = 255f,
    val color: Int,
    val size: Float
)

data class FloatingText(
    var text: String,
    var x: Float,
    var y: Float,
    var vy: Float = -110f,
    var alpha: Float = 255f,
    val color: Int
)

enum class SpecialWeapon {
    BOULDER,
    FREEZE,
    BARRICADE
}
