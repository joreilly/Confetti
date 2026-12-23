# Checks, case by case

`text-fit`, `curved-edge`: 6 new warnings. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| new warning | `androidmakers-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A room with a name so long that the line has to be cut before the arrow" is cut to "A room with a name s…" | 158.5, 9.0, 292.0, 22.0 |  |
| new warning | `androidmakers-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A very long session title that keeps going to check how the card wraps at two l…" is cut to "A very long session title that keeps going to check how the card wra…" | 12.0, 25.0, 292.0, 58.0 |  |
| new warning | `confetti-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A room with a name so long that the line has to be cut before the arrow" is cut to "A room with a name so l…" | 146.5, 8.0, 292.0, 21.0 |  |
| new warning | `confetti-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A very long session title that keeps going to check how the card wraps at two l…" is cut to "A very long session title that keeps going to check how the card wra…" | 12.0, 23.0, 292.0, 56.0 |  |
| new warning | `devfest-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A room with a name so long that the line has to be cut before the arrow" is cut to "A room with a na…" | 177.5, 8.0, 292.0, 21.0 |  |
| new warning | `devfest-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A very long session title that keeps going to check how the card wraps at two l…" is cut to "A very long session title that keeps going to check how the card wra…" | 12.0, 23.0, 292.0, 56.0 |  |
