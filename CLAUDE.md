# Mandatory context-saving rules

30 context-engineering skills live in `.claude/skills/`. Always apply them:

- Long work / compaction / end of session → `context-compression`, `session-handoff`, `handoff`
- Context filling up, token budget, pruning → `context-optimization`, `context-engine`, `context-engineering`
- Quality dropping as chat grows → `context-degradation`
- Big outputs or notes → `filesystem-context` (write to files, read back only what's needed)
- Bloated CLAUDE.md/AGENTS.md → `context-doctor`; reviewing an agent's context → `context-engineering-review`
- Memory across sessions → `memory-systems`; sub-agents → `multi-agent-patterns`
- Already installed on this account too: `token-efficiency-audit`, `caveman` (short replies), `agentic-council:handover`

Defaults: read only needed lines, grep before reading, offload large tool output to files, summarize before compaction, never re-read a file you just edited.
