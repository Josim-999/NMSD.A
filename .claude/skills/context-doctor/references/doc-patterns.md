# Documentation Structure Patterns

Reference patterns for common project types. Use during Step 3 (Generate Report)
to recommend the right structure for the project being audited.

## Single App (Next.js, Rails, Django, etc.)

```
project/
├── CLAUDE.md              # <50 lines: navigation, project-specific rules
├── AGENTS.md              # Topology, commands, env vars, commit conventions
├── .claude/rules/
│   ├── api-patterns.md    # paths: src/app/api/**
│   └── testing.md         # paths: **/*.test.*
└── docs/                  # Human-facing docs, NOT agent context
```

**Key principle**: One AGENTS.md at root. Use `.claude/rules/` with `paths:`
for directory-specific patterns so they only load when relevant.

## Monorepo (Turborepo, Nx, pnpm workspaces)

```
monorepo/
├── CLAUDE.md              # <50 lines: read order, cross-package rules
├── AGENTS.md              # Workspace map, shared commands, env vars
├── packages/
│   ├── api/
│   │   └── AGENTS.md      # What this package does, key files, gotchas
│   ├── web/
│   │   └── AGENTS.md      # Framework-specific patterns
│   └── shared/
│       └── AGENTS.md      # Shared types, utilities
└── .claude/rules/
    ├── trpc.md             # paths: packages/api/**, packages/trpc/**
    └── prisma.md           # paths: packages/db/**
```

**Key principle**: Each workspace gets its own AGENTS.md with only what's
unique to that package. Root AGENTS.md handles cross-cutting concerns.
Never duplicate facts between root and workspace — reference instead.

## Library / SDK

```
library/
├── CLAUDE.md              # <50 lines: focus on contribution patterns
├── AGENTS.md              # Build, test, publish commands, architecture
├── .claude/rules/
│   └── api-surface.md     # paths: src/**
└── docs/                  # Human-facing API docs
```

**Key principle**: Distinguish between internal patterns (AGENTS.md) and
public API docs (docs/ — not loaded into context). Don't duplicate API
examples in agent context; they're in the code and tests.

## Hybrid (App + Library packages)

```
hybrid/
├── CLAUDE.md              # <50 lines: routing between concerns
├── AGENTS.md              # Top-level topology, commands
├── apps/
│   └── web/
│       └── AGENTS.md      # App-specific patterns
├── packages/
│   └── sdk/
│       └── AGENTS.md      # Library-specific patterns
└── .claude/rules/
    ├── app-routing.md      # paths: apps/**
    └── sdk-exports.md      # paths: packages/sdk/**
```

**Key principle**: Apps and libraries have different agent needs. Keep their
contexts separated so working on the app doesn't load library details.

## Common Mistakes by Project Type

| Mistake | Where It Happens | Fix |
|---|---|---|
| Duplicating workspace commands in root | Monorepo | Root has `turbo run dev`, packages don't repeat |
| README content in CLAUDE.md | All types | README is for humans, CLAUDE.md is for agents |
| Global rules files | All types | Add `paths:` frontmatter to `.claude/rules/` |
| API docs in AGENTS.md | Library | Reference docs/ or code, don't duplicate |
| Same env vars in multiple AGENTS.md | Monorepo | Single list in root AGENTS.md |
