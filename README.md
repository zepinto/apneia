# Apneia

A silent, dark blue and green underwater puzzle game for Android. The Child holds their breath; a hugged bubble is a second pair of lungs that shrinks as it is breathed.

The story and the riddles are in [SCREENPLAY.md](SCREENPLAY.md) (spoilers). Test builds are under Releases.

## Play

- **Left thumb, drag:** swim or walk.
- **Right thumb, hold:** hug a bubble, tip a bucket, take a stone. Release lets the bubble go.
- **Right thumb, tap:** breathe out one small bubble.
- **Right thumb, flick down:** drop the stone.
- **Back:** pause; back again returns to the title. On the title, the small circles are the places reached so far.

## Build

`./gradlew testDebugUnitTest assembleRelease`

Kotlin and the Android SDK only, no game engine. `sim/` is the physics and the levels, with no Android in it: a bot plays every riddle in the unit tests, and also proves that the shortcuts fail. `Painter.kt` draws everything in code. `./gradlew testDebugUnitTest --tests '*FilmTest*' -Pfilm=0` draws stills of the bot's run into `screens/`.

Sounds and music are made with ElevenLabs by `tools/audio.py` from the prompts in `tools/audio.json`.
