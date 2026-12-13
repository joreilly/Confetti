# :livery

Confetti's server-driven UI: each conference's [Livery](https://github.com/yschimke/livery)
templates (Remote Compose documents) drawn in place of Confetti's own composables, with those
composables as the fallback.

- Every variant of `:androidApp` and `:wearApp` depends on this module, and Firebase Remote
  Config decides at launch whether it draws: `livery_enabled` is off by default, so the apps draw
  Confetti's own composables (and the watch offers its own widgets) and never build Livery until
  Remote Config sets it to `true`, for every conference. There's no per-conference setting: change
  or remove a conference's server templates instead. `-Pconfetti.livery.arm=native|livery` pins
  it for QA.
- Debug builds refresh the catalogs from the `livery-templates` branch, whose manifests aren't
  signed yet; release builds draw only the catalogs bundled into the APK.
- The module builds, tests and renders its previews in its own `debug` and `release`, like any
  library.

The catalogs it draws, the A/B test and the findings from building it are in
[`livery/catalog/README.md`](../catalog/README.md).
