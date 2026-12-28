# Live cards (prototype)

Two Livery cards with live data: a sessions list that follows Apollo's cache, and [a poll](#a-poll) on
Confetti's own GraphQL server. No app uses this module, and it is only in the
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

## A poll

![The same poll with its data in the app and on the server, after it closed](poll.png)

`LivePollTest` runs Confetti's own server, with its GraphQL schema, over HTTP and WebSockets, and several
phones at once. The poll is one composable, `PollDesign`, played in two ways:

- **The app has the data** (`LivePoll`). It asks GraphQL for the poll, follows a subscription or asks
  again every few seconds, and gives the poll to a Livery card.
- **The server has the data** (`PollDocument`). It writes the poll into the document and streams that and
  its changes. The app needs a player and an address, with no GraphQL and no code for polls.

What we measured on one machine, with 75 ms added each way and nothing compressed. Bytes are for three
options, then ten. Each is a run or a few, so take the times as rough.

| | The app has the data | The server has the data |
| --- | --- | --- |
| Poll on screen | 222 to 244 ms, 0.8 and 1.3 kB (the template was already there) | 351 to 554 ms, 2.7 and 6.8 kB |
| Somebody else votes | 437 and 935 B | 63 and 64 B |
| You vote | shows after 10 to 13 ms | shows after 198 to 230 ms |

```sh
# The numbers above, and a film of both in build/pictures/poll.mp4 (needs ffmpeg)
./gradlew -Pconfetti.livery=../livery -Plivery.rcPlayers=../rc-players :livery:live:test -Plive.record=true
```

### Why a poll has a revision

Other people's votes and the answer to yours arrive in any order. `LivePoll` puts your vote on top of the
newest counts until it sees a poll at least as new as the answer, so the count never steps back or counts
you twice. Apollo's own `optimisticUpdates` is a fixed value, which hides everyone else's votes until
the answer arrives.

### What a real poll needs

- **Storage.** Only the test conference has polls, in memory. A real one needs Datastore, with one entity for
  each person's vote so that a vote sent twice counts once, and account deletion has to remove them.
- **Someone to run it:** a way to write, open and close a poll.
- **Who votes.** A vote needs a user id, so sign-in or an anonymous one.
- **Changes across instances.** Each server only hears its own votes. Asking again every few seconds needs
  neither that nor WebSockets, so start there. Cloud Run says not to use end-to-end HTTP/2 with WebSockets,
  and our Terraform turns it on (`h2c`), so subscriptions need that settled first.
- **Published modules with an Android target,** and a slot in the app. That is an app change: older
  clients would show no poll.

### Gotchas

- Galak 0.0.0's newer WebSocket handler sends `data` where the protocol says `next`, and `complete`
  after the first event, so the server uses the older protocol.
- The JDK's WebSocket client sometimes never reports that a connection ended (3 of 51 tries), so the
  test's phones use OkHttp (0 of 7,020).
