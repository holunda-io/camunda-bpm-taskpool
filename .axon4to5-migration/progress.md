# Axon Framework 4 → 5 Migration — Progress

> Single source of truth. A fresh session reads this alone and resumes with zero clarifying questions.
> **Protocol:** rewrite the relevant section, THEN commit. Never split work and bookkeeping.

## ▶︎ RESUME HERE

- **next:** Establish compilation prerequisites, then migrate aggregates.
- **recipe-loop:** aggregate (1/8)
- **recipe:** aggregate
- **source:** _e.g. `org.example.Order`_
- **verify:** _exact command_
- **tree:** _clean — last commit `<sha>` / dirty (previous session crashed)_
- **awaiting-caller:** no

---

## Selection arguments (frozen frame)

```
framework=axon configuration=spring mode=project execution=inline skip-openrewrite=true max-subagents=0 auto=false
```

---

## OpenRewrite

```
status: success
ts: —
note: OpenRewrite already ran before this invocation; skipped at user request.
```

---

## Recipe status

| # | Recipe | Status | Items done/total | Last commit |
|---|--------|--------|------------------|-------------|
| 1 | aggregate | pending | 0/? | — |
| 2 | event-processor | pending | 0/? | — |
| 3 | command-gateway | pending | 0/? | — |
| 4 | query-gateway | pending | 0/? | — |
| 5 | query-handler | pending | 0/? | — |
| 6 | interceptors | pending | 0/? | — |
| 7 | saga | skipped | 0/0 | — |
| 8 | event-store | pending | 0/? | — |

Legend: `pending` · `in-progress` · `done` · `partially-blocked` · `skipped`

---

## Queue

| # | recipe | source | status | last-commit | notes |
|---|--------|--------|--------|-------------|-------|

---

## Caller decisions log

_none yet_
