# :livery

Confetti's server-driven UI: each conference's [Livery](https://github.com/yschimke/livery)
templates (Remote Compose documents) drawn in place of Confetti's own composables, with those
composables as the fallback.

- Every variant of `:androidApp`, `:wearApp` and `:tvApp` depends on this module (the TV draws
  its displays' session cards through `confetti/session@1`: a series' `device=tv` design, else its
  own session design, else the TV's card), and Firebase Remote Config decides at launch whether it
  draws. On the phone and watch `livery_enabled` is on by default, so they draw Livery for every
  conference from the first launch; Remote Config setting it to `false` draws Confetti's own
  composables (and the watch's own widgets) instead, with Livery never built. The TV still
  defaults to off: it draws its own cards until Remote Config sets it to `true`. There's no per-conference setting: change
  or remove a conference's server templates instead. `-Pconfetti.livery.arm=native|livery` pins
  it for QA.
- Every build refreshes the catalogs from the `livery-templates` branch. Release builds accept
  only manifests signed by the *Livery templates* workflow's key, whose public half is
  [`signing/confetti.pub`](signing/); debug builds also take unsigned channels (a PR's, a fork's,
  `-Pconfetti.livery.templates=…`). Without that file, release builds don't fetch at all and draw
  the catalogs bundled into the APK.

## Signing the templates channel

Once, by a maintainer:

1. `./gradlew :livery:catalog:liveryKeygen` writes `livery/catalog/build/livery-keys/confetti.key`
   (private) and `confetti.pub` (public, base64).
2. Add the **contents** of `confetti.key` as the repository's `LIVERY_SIGNING_KEY` Actions secret
   (Settings → Secrets and variables → Actions). Don't commit it or paste it anywhere else; delete
   the local copy once it's saved (`*.key` is git-ignored).
3. Commit `confetti.pub` as `livery/android/signing/confetti.pub`.

From then on the workflow signs every channel it publishes and checks each against that public key
(`verifyLiveryChannels`), so it never publishes one release builds would refuse. To rotate, repeat
with a new key: apps trust only the key they were built with, so publish with the new key once
the release carrying its `.pub` is out.
- The module builds, tests and renders its previews in its own `debug` and `release`, like any
  library.

The catalogs it draws, the A/B test and the findings from building it are in
[`livery/catalog/README.md`](../catalog/README.md).
