# Checks, case by case

`text-fit`, `curved-edge`: 1 warning already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `kotlinconf-speaker-header/in-app 280-maxx0-maxdp level-7 androidx host/long` | 360×400 | text-fit: "A speaker name that runs to sixty characters, just to check!" is cut to "A speaker name that runs to sixty characters, just…" | 18.0, 160.0, 342.0, 240.0 |  |
