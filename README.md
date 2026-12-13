# ZombieSmash Remake (Android)

A lightweight, physics-driven castle-defense & zombie-flicking Android game built in **Kotlin** using hardware-accelerated `SurfaceView` rendering. Designed for smooth 60 FPS performance and low memory overhead (4 GB RAM friendly).

## Features
- **Multi-Touch Ragdoll Flinging & Tap-to-Stomp:** Grab and fling multiple zombies simultaneously into the air or onto other zombies, or rapidly tap weaker walkers to stomp them.
- **Day/Night Wave Progression & Upgrade Shop:** Survive increasingly intense zombie hordes across Days, earning coins to reinforce your survivor house, repair damage, and upgrade special weapons.
- **Special Weapons with Cooldowns:**
  - **Rolling Boulder:** Launches a heavy stone sphere across the yard that crushes zombies in its path.
  - **Liquid Nitrogen:** Flash-freezes all zombies on screen, slowing them and making them brittle to impacts.
  - **Hay Barricade:** Drops a physical defensive barrier in front of your house.
- **Custom Vector Art & Juice:** Articulated zombie animations, house damage states, floating damage numbers, screen shake, and optional asset hooks for custom fonts/audio.

## How to Build via GitHub Actions (No Local Android Studio Required)
1. Create a new repository on GitHub (e.g., `ZombieSmashRemake`).
2. Extract this ZIP and push all files to the `main` branch.
3. Open the **Actions** tab in your GitHub repository.
4. Once the **Build Android APK** workflow finishes, download the **`ZombieSmashRemake-debug-apk`** artifact and install `app-debug.apk` on your Android device.

## Optional: Restoring Original Font / Audio
You can optionally drop custom `.ogg` audio files or a `.ttf` font into `app/src/main/assets/`:
- `app/src/main/assets/survi.ttf` (automatically loaded as the UI display font if present)
- `app/src/main/assets/bgm.ogg` (automatically looped as background music if present)
