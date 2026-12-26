# Checks, case by case

`text-fit`, `curved-edge`: 2 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `droidcon-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty cha…" | 44.0, 17.0, 256.0, 35.0 |  |
| warning (before too) | `droidcon-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty…" | 44.0, 49.0, 256.0, 67.0 |  |
