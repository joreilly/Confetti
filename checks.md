# Checks, case by case

`text-fit`, `curved-edge`: 6 new warnings. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| new warning | `androidmakers-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| new warning | `androidmakers-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
| new warning | `confetti-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| new warning | `confetti-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
| new warning | `devfest-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "A speaker name at forty characters long" is cut to "A speaker name at forty charact…" | 44.0, 19.0, 256.0, 33.0 |  |
| new warning | `devfest-schedule-card/in-app 60-maxx116-maxdp level-7 androidx host/long` | 276×156 | text-fit: "Another speaker name, forty characters l" is cut to "Another speaker name, forty cha…" | 44.0, 51.0, 256.0, 65.0 |  |
