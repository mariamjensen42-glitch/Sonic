# Domain Docs

How the engineering skills should consume this repo's domain documentation when exploring the codebase.

## Layout: single-context

This repo is single-context: one `CONTEXT.md` at the repo root, system-wide decisions in `docs/adr/`.
(The five Gradle modules — `:app :domain :data :presentation :benchmark` — are layers of one product,
not separate bounded contexts.)

## Before exploring, read these

- **`CONTEXT.md`** at the repo root — the design-language glossary, not a data-model one:
  *Expressive moment*, *Quiet surface*, *Hero*, *Color field*, *Shape morph*, each with an
  "avoid these synonyms" note. Use these terms when you describe UI decisions.
- **`docs/adr/`**: read ADRs that touch the area you're about to work in. Numbers are referenced from
  `AGENTS.md` and `CHANGELOG.md` (e.g. ADR-0005: the dynamic backdrop / "paused means frozen" rule);
  ADR-0006 onward are stored here as files (0001–0003: 歌单广场 scope, file cache, play-all deferral).
  If an ADR body is referenced but absent, say so and rely on the code.
- `AGENTS.md` is the project rulebook (modules, package names, MVI naming, build bans — the ban on
  running Gradle being the highest-priority rule). `CLAUDE.md` lists where `AGENTS.md` has drifted
  from the code — where they disagree, the code wins.

If any of these files don't exist, **proceed silently**. Don't flag their absence; don't suggest
creating them upfront. The `/domain-modeling` skill (reached via `/grill-with-docs` and
`/improve-codebase-architecture`) creates them lazily when terms or decisions actually get resolved.

## File structure

```
/
├── AGENTS.md          ← project rulebook (authoritative)
├── CLAUDE.md          ← drift notes against AGENTS.md
├── CONTEXT.md         ← design-language glossary
├── docs/
│   ├── adr/           ← 0001–0003 歌单广场；0004–0005 只在 AGENTS.md/CHANGELOG 里被引用
│   ├── agents/        ← this file, issue-tracker.md, triage-labels.md
│   └── design/        ← Apple Music port, player spec, …
├── app/ domain/ data/ presentation/ benchmark/
```

## Use the glossary's vocabulary

When your output names a domain concept (in an issue title, a refactor proposal, a hypothesis, a test name), use the term as defined in `CONTEXT.md`. Don't drift to synonyms the glossary explicitly avoids.

If the concept you need isn't in the glossary yet, that's a signal: either you're inventing language the project doesn't use (reconsider) or there's a real gap (note it for `/domain-modeling`).

## Flag ADR conflicts

If your output contradicts an existing ADR, surface it explicitly rather than silently overriding:

> _Contradicts ADR-0005 (dynamic backdrop), but worth reopening because…_
