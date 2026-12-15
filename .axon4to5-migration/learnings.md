# Axon Framework 4 → 5 Migration — Learnings

Append-only. One dated entry per fired Learning Trigger — see the canonical list and the governing
rule (*capture any surprise that helps the next recipe run more smoothly*) in
`references/recipes/DEFAULT.md § Learning Triggers`. Read on demand — `progress.md` is the source of
truth for state.

```
## YYYY-MM-DD — <one-line headline>
**Recipe:** axon4to5-<component>      (or `—` for orchestrator / debug-loop learnings not bound to a recipe)
**Trigger:** <tag from § Learning Triggers, or other:<short-tag>>
**Where:** `<fqn>` | `<file:line>` | `<module>` | project-wide      (best-effort location — NEVER blank)
**Surprise:** what was unexpected.
**Resolution:** what was done. Link to commit `<sha>` if applicable.
```

---

## 2026-12-15 — Kotlin compilation requires access outside the workspace
**Recipe:** —
**Trigger:** project-shape
**Where:** project-wide
**Surprise:** The first Maven compile failed before source compilation because Kotlin writes daemon files under ~/.local/share/kotlin, outside the sandbox.
**Resolution:** Requested the required Maven escalation; compile diagnostics are in /tmp/polyflow-af5-compile.log.

## 2026-12-15 — OpenRewrite left event annotation imports unresolved
**Recipe:** axon4to5-aggregate
**Trigger:** compile-error
**Where:** core/datapool/datapool-event
**Surprise:** The baseline compile stops in kapt with `NonExistentClass cannot be converted to Annotation` for DataEntry event classes, before core aggregates can compile.
**Resolution:** Inspect the rewritten Event/EventTag imports and the event module dependency set before proceeding with aggregate verification.
