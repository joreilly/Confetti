# Checks, case by case

`text-fit`, `curved-edge`: 10 warnings already there before this change. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| warning (before too) | `droidcon-section-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×32 | text-fit: "A section title at its forty-char limit!" is cut to "A section title at it…" | 16.0, 0.0, 184.0, 17.5 |  |
| warning (before too) | `droidcon-session-header-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×140 | text-fit: "A very long session title that keeps going to check how the header wraps at thr…" is cut to "A very long session title that keeps going to c…" | 14.0, 12.0, 186.0, 67.0 |  |
| warning (before too) | `droidcon-session-header-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×140 | text-fit: "A room with a thirty-char name" is cut to "A room with a thir…" | 14.0, 130.0, 186.0, 148.5 |  |
| warning (before too) | `droidcon-session-wear/in-app 160-279x0-maxdp level-7 androidx host/default` | 200×132 | text-fit: "Building adaptive apps with Compose" is cut to "Building adaptive apps with Comp…" | 12.0, 12.0, 188.0, 49.0 |  |
| warning (before too) | `droidcon-session-wear/in-app 160-279x0-maxdp level-7 androidx host/default` | 200×132 | text-fit: "Jane Doe, John Smith" is cut to "Jane Doe, John…" | 12.0, 69.5, 156.0, 88.0 |  |
| warning (before too) | `droidcon-session-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×132 | text-fit: "A very long session title that keeps going to check how the card wraps at two l…" is cut to "A very long session title tha…" | 12.0, 12.0, 188.0, 49.0 |  |
| warning (before too) | `droidcon-session-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×132 | text-fit: "Speaker One, Speaker Two, Speaker Three, Speaker Four" is cut to "Speaker One,…" | 12.0, 69.5, 156.0, 88.0 |  |
| warning (before too) | `droidcon-session-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×132 | text-fit: "Room with a long name" is cut to "Room with a lo…" | 12.0, 88.0, 156.0, 106.5 |  |
| warning (before too) | `droidcon-speaker-header-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×196 | text-fit: "A speaker name that runs to sixty characters, just to check!" is cut to "A speaker name that runs to sixt…" | 14.0, 94.0, 186.0, 131.0 |  |
| warning (before too) | `droidcon-speaker-header-wear/in-app 160-279x0-maxdp level-7 androidx host/long` | 200×196 | text-fit: "A job title and a company name that wraps over two lines and keeps on going on." is cut to "A job title and a company name th…" | 14.0, 135.0, 186.0, 172.0 |  |
