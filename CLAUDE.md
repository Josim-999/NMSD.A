# Context-saving rules

Context-engineering skills live in `.claude/skills/` (27 skills). Use them to keep the context window small:

- Long sessions / compaction / handoffs → `context-compression`, `filesystem-context`
- Context filling up, token budget, pruning → `context-optimization`, `context-engine`, `context-engineering`
- Model getting worse as chat grows → `context-degradation`
- Reviewing a prompt or agent's context → `context-engineering-review`
- Memory across sessions → `memory-systems`; sub-agents → `multi-agent-patterns`

Defaults: read only the lines you need, offload big tool output to files, summarize before compaction, don't re-read files you just edited.
