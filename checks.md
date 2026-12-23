# Checks, case by case

`text-fit`, `curved-edge`: 2 new warnings. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| new warning | `kotlinconf-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A room with a name so long that the line has to be cut before the arrow" is cut to "A room with a name so lo…" | 139.0, 9.0, 292.0, 25.5 |  |
| new warning | `kotlinconf-chat-item/in-app 200-maxx0-maxdp level-7 androidx host/long` | 340×300 | text-fit: "A very long session title that keeps going to check how the card wraps at two l…" is cut to "A very long session title that keeps going to check how the card wraps at…" | 12.0, 28.5, 292.0, 71.5 |  |
