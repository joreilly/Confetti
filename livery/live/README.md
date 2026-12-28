# Live sessions list (prototype)

A Livery sessions list that follows Apollo's cache. No app uses this module, and it is only in the
build when Confetti is built beside Livery and rc-players sources, whose modules for it aren't published.

![The list, after a tap on a star, and after new data and a refused bookmark](live-sessions.png)

## Run it

```sh
# ../livery at agent/project-thread-4onu2u, ../rc-players at agent/project-thread-4onu2u
./gradlew -Pconfetti.livery=../livery -Plivery.rcPlayers=../rc-players :livery:live:test
```

The tests run the real `ConfettiRepository` and Apollo cache against a server in memory, draw the
list with the Compose player and write the pictures above to `build/pictures`.

## How it works

- `SessionList`, with a `SessionRow` for each session, is the one class for the contract, the data and the
  template. The contract declares its inputs from their properties, so a wrong name doesn't compile.
- `LiveSessions` watches the sessions and bookmarks queries and makes one dataset of them. It calls
  the existing `ConfettiRepository.addBookmark` and `removeBookmark`; no existing app code changed.
- Livery (`livery-live`, see its `docs/LIVE_DATA.md`) finds the smallest change and applies it to
  the document on screen. A tapped star changes one row.
- **Apollo already does the hard half of a reactive database**: it shows a bookmark before the server
  answers, takes it back if the server refuses, and tells every watcher. rc-players' numbered
  mutations aren't needed when the cache and the card are in one process. They would be for a card
  drawn on a server.

## What we learned

- **Two quick bookmarks can blink.** With two stars tapped one after the other, the second went off
  and on again in 4 of 40 tries (server answering in 20 ms); one at a time, 0 of 40. It always ended
  right. This is in the repository and Apollo's cache, not in the card, so the app's own screens
  could show it too. A likely cause, not confirmed: Apollo removes the optimistic value before the
  answer is written, and the cache is set to write in the background.
- **The Android app doesn't build in this workspace.** With Livery from source, Gradle can't resolve
  `livery-share` for Android, and the rc-players modules have no Android target. Only this JVM module does.
- The list has no images: a row can't carry one yet.
