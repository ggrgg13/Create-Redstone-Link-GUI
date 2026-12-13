# Documentation

This folder is **tracked in git on purpose**. It holds the engineering record for this mod:
what we found, what we decided, and what is still outstanding. Do not add it to `.gitignore`,
and do not delete completed items — tick the checkbox and leave the item in place so the
history of a decision stays readable.

## Contents

| File | Purpose |
|---|---|
| [`CODE-REVIEW.md`](CODE-REVIEW.md) | Baseline code-quality review of `1.21.1-1.9.2`. Permanent record — do not rewrite, append amendments instead. |
| [`ROADMAP.md`](ROADMAP.md) | Phased plan of work derived from the review. This is the **live progress tracker**. |
| [`REFERENCE-SOURCES.md`](REFERENCE-SOURCES.md) | Upstream source repos for every integrated mod: links, pinned commits, and the one-command setup that clones them into `_references/`. |
| [`../AGENTS.md`](../AGENTS.md) | Repo conventions for contributors and automated agents: build commands, architecture map, invariants. |
| [`TEST-PROCEDURE.md`](TEST-PROCEDURE.md) | Manual verification procedure, with a roadmap-to-section coverage table. |
| [`COMPATIBILITY.md`](COMPATIBILITY.md) | Why each optional-integration bridge looks the way it does, what is verified, and what is not. Read before touching `compat/` or any `*Helper`. |
| [`COMPAT-VERSIONS.md`](COMPAT-VERSIONS.md) | Which upstream build each optional integration's code targets, how that was determined, and where to start diffing when that mod updates. |

## How to use the roadmap

1. Pick the highest unchecked item in the lowest-numbered open phase. Phase 0 and Phase 0.5
   run side by side — the audits are not blocked on the fixes.
2. Work it. Keep the change scoped to one item where possible.
3. When it is done **and verified** (builds, and the stated acceptance criterion actually
   passes in a dev client/server run), flip that item's `- [ ] **Status** — todo` line to
   `- [x] **Status** — done (<version>)` in the same commit as the fix.
4. If an item turns out to be wrong or no longer worth doing, do not silently delete it.
   Mark it `- [x] **Status** — won't fix: <reason>` and leave it visible.
5. Update the dashboard counts at the top of `ROADMAP.md` when item counts change.
6. **Audit items (`AUD-*`) additionally edit [`AGENTS.md`](../AGENTS.md).** An audit exists to
   validate or retire a rule written there; closing one without touching `AGENTS.md` means it
   has not actually been done. A rule that fails its audit is deleted, not preserved —
   deleting it is a successful audit.

## Conventions

- One roadmap item per commit where practical; the commit message references the item ID
  (e.g. `SEC-01: add mayInteract/mayBuild guards to all payload handlers`).
- Anything that changes user-visible behaviour gets a `CHANGELOG.md` entry under a new version heading.
- Decisions that are not obvious from the code get a line in the roadmap's *Decision log*.