# Cards the app has never heard of

A prototype: one place in the app where the server can put a card of any kind, a poll or a rating here,
with no code for that kind in the app. A new kind needs the server and the Livery catalog, not a release.
No app uses this module. It is on published Livery (`livery` in `libs.versions.toml`), unlike
[`livery/live`](../live/README.md).

![The same open app before and after the rating was published](cards.png)

The app on the left was open when the rating was published. On the right is the same app, not restarted.

```sh
# Confetti's own server, a signed catalog, and one or two apps
./gradlew :livery:server-cards:test
```

## Who has what

| | Has | Where |
| --- | --- | --- |
| The app | A place (`home`), an address for the server and one for the catalog, and the key to trust | `src/main`, `InstalledApp` |
| The server | The cards of a place: an id, a kind (`confetti.poll`) and JSON. It checks and counts each answer | `Cards.kt` in `backend/service-graphql` |
| The catalog | For each kind, a contract, a [projection](https://github.com/yschimke/livery/blob/main/docs/PROJECTIONS.md) from the JSON to the contract, a design, and all of the words | `src/test/…/catalog` |

1. `PlaceCards` asks `cards(place)` every few seconds while the place is on screen.
2. `CardDesigns` runs the catalog's projection for the card's kind, and Livery draws the design. For a kind
   the catalog doesn't have, it asks for a newer catalog, at most once in five minutes. Until one has it, nothing shows.
3. A contract's action of the kind `app:answer-card` goes to `answerCard` with the action's name and the
   arguments its contract declares. The answer is the card as it is afterwards.

Why an answer didn't count is a code (`CLOSED`, `SIGN_IN_NEEDED`, or the app's own `NOT_SENT`), which
the catalog puts into words.

## What it can't do

- **Show an answer before the server has it.** A vote shows after a round trip: 167 to 177 ms with 75 ms
  added each way. `optimisticUpdate` in the design would show it at once, still with no code
  for polls, but needs the unpublished modules that `livery/live` uses.
- **Lists of any length.** A design has a row for each choice there may be, six here.
- **Anything but answer the server.** Opening a session, or asking someone to sign in, needs an action the app has.

## Before an app could use it

- The app needs `CardPlace` on a screen, on every platform it is for. This module is JVM only. Apps
  already installed would show no cards.
- The server keeps cards in memory, for the test conference only. Real ones need storage and
  someone to run them, as [a real poll](../live/README.md#what-a-real-poll-needs) does.
- A catalog can put words and buttons in front of people as soon as it is published, so the review
  of a catalog's pull request matters as much as a release's.

## Gotchas

- The projections' CEL has no sum, so the server sends the total number of votes beside the options.
- A list's fields in a Livery contract can't be floats, so a share is a whole percentage.
