# Checks, case by case

`text-fit`, `curved-edge`: 3 new warnings. Bounds are left, top, right, bottom in dp.

| | Case | dp | Found | Bounds | Pictures |
|---|---|---|---|---|---|
| new warning | `droidcon-session-link/snapshot 600-600x315-315dp level-7 androidx baked:light/long` | 600×315 | text-fit: "A very long session title that keeps going to check how the picture wraps at th…" is cut to "A very long session title that keeps going to check how the picture wraps at th…" | 40.0, 59.5, 564.0, 190.0 |  |
| new warning | `droidcon-session-link/snapshot 600-600x315-315dp level-7 androidx baked:light/long` | 600×315 | text-fit: "Thirty-two characters of time xx · A room with a thirty-char name" is cut to "Thirty-two characters of time xx · A room with…" | 40.0, 201.5, 564.0, 228.0 |  |
| new warning | `droidcon-session-link/snapshot 600-600x315-315dp level-7 androidx baked:light/long` | 600×315 | text-fit: "A speaker with a long name, Another speaker, A third speaker, And a fourth one,…" is cut to "A speaker with a long name, Another speaker, A third speak…" | 220.0, 238.0, 564.0, 291.0 |  |
