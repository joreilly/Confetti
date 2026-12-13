# :livery

Confetti's server-driven UI: each conference's [Livery](https://github.com/yschimke/livery)
templates (Remote Compose documents) drawn in place of Confetti's own composables, with those
composables as the fallback.

- Every variant of `:androidApp` depends on this module, and Firebase Remote Config decides at
  launch whether it draws: `livery_enabled` is off by default, so the app draws Confetti's own
  composables and never builds Livery until Remote Config sets it to `true`. Then each series'
  `sdui_<series>` arm (`native` or `livery`) applies. `-Pconfetti.livery.arm=native|livery` pins
  the arm, switch included, for QA.
- Debug builds refresh the catalogs from the `livery-templates` branch, whose manifests aren't
  signed yet; release builds draw only the catalogs bundled into the APK.
- The Wear app still depends on it only in its `sduiDebug` build type, where Livery is on unless
  Remote Config turns it off.
- The module builds, tests and renders its previews in its own `debug` and `release`, like any
  library.

The catalogs it draws, the A/B test and the findings from building it are in
[`livery/catalog/README.md`](../catalog/README.md).
