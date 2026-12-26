# Checks, case by case

`text-fit`, `curved-edge`: 6 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `androidmakers-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| warning (before too) | `androidmakers-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
| warning (before too) | `confetti-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| warning (before too) | `confetti-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
| warning (before too) | `devfest-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| warning (before too) | `devfest-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
