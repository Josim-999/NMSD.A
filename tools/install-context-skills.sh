#!/bin/bash
# Install context-saving skills + user CLAUDE.md for every session (never fail the session)
S=/tmp/ccskills; K="$HOME/.claude/skills"; mkdir -p "$S" "$K"
get() { [ -d "$S/$2" ] || GIT_LFS_SKIP_SMUDGE=1 timeout 120 git clone -q --depth 1 "https://github.com/$1" "$S/$2"; }
get nimadorostkar/claude-skills-collection a && cp -r "$S/a/skills/ai/context-engineering" "$K/"
get mohitagw15856/pm-claude-skills b && cp -r "$S/b/skills/context-engineering-review" "$K/"
get borghei/claude-skills c && cp -r "$S/c/engineering/context-engine" "$K/"
get muratcankoylan/agent-skills-for-context-engineering d && cp -r "$S/d/skills/"* "$K/"
get claude89757/claude-code-context-skills e && cp -r "$S/e/skills/"* "$K/"
get rb17080/session-handoff f && cp -r "$S/f/session-handoff" "$K/"
get KitsuneKode/skills g && cp -r "$S/g/skills/context-doctor" "$K/" && rm -f "$K/context-doctor/Skill.md"
get mattpocock/skills h && cp -r "$S/h/skills/productivity/handoff" "$K/" && rm -rf "$K/handoff/agents"
cat > "$HOME/.claude/CLAUDE.md" <<'MD'
# Mandatory context-saving rules (all projects)
Context-engineering skills are installed in ~/.claude/skills. Always apply them:
- Long work, compaction, end of session -> context-compression, session-handoff, handoff
- Context filling up / token budget -> context-optimization, context-engine, context-engineering
- Quality dropping as chat grows -> context-degradation
- Big outputs or notes -> filesystem-context (write to files, read back only what's needed)
- Bloated CLAUDE.md/AGENTS.md -> context-doctor; reviewing an agent's context -> context-engineering-review
- Memory across sessions -> memory-systems; sub-agents -> multi-agent-patterns
Defaults: read only needed lines, grep before reading, offload large tool output to files,
summarize before compaction, never re-read a file you just edited, keep replies short.
MD
true
