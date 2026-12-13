# ZombieSmash Remake (Android / Kotlin)

A physics-driven Android arcade defense game built with Kotlin and `SurfaceView`, featuring multi-touch zombie flinging, tap-to-stomp combat, special weapons (Boulder, Freeze, Barricade), day-by-day upgrades, and both 2D pixel-art zombies and Mixamo-rigged **Muscular Zombie** sprites.

## Project Structure

- `app/src/main/java/com/remake/zombiesmash/` — Game loop, physics engine, multi-touch input, sprite rig manager, and procedural audio.
- `app/src/main/assets/zombies/normal/` — 384x384 pixel-art sprite sheets for Walker, Runner, and Brute zombies.
- `app/src/main/assets/zombies/muscular/` — 512x512 baked sprite sheets (`running`, `stumbling`, `flying_back_death`, `dying`, `crawl`, `stand_up`, `lift_drag`) and `rig_anchors.json` bone anchor metadata for the Muscular Zombie.
- `.github/workflows/android.yml` — Automated GitHub Actions debug APK build workflow.

## Uploading to GitHub

1. Extract this archive into your local repository folder (or upload the extracted files directly to your GitHub repository root).
2. Commit and push to `main`:
   ```bash
   git add .
   git commit -m "Add Muscular Zombie rig sprite sheets and animations"
   git push origin main
   ```
3. GitHub Actions (`.github/workflows/android.yml`) will automatically build the debug APK on push.
