# Uploadable skill zips

Each zip is one skill (30 total). See CLAUDE-AI-PREFERENCES.txt to make them "mandatory" in claude.ai chats. To make a skill available in every claude.ai chat on your account:
claude.ai → Settings → Capabilities → Skills → Upload skill → pick the zip.

To make them available in every Claude Code project on your own computer, copy the folders from
`.claude/skills/` into `~/.claude/skills/`.

Sources: nimadorostkar/Claude-Skills-collection, muratcankoylan/agent-skills-for-context-engineering,
mohitagw15856/pm-claude-skills, borghei/Claude-Skills, claude89757/claude-code-context-skills.
Licenses are in `.claude/skills-licenses/`. borghei's license is MIT + Commons Clause (no selling).
claude89757/claude-code-context-skills ships no license file.

Added later: rb17080/session-handoff (MIT), mattpocock/skills `handoff` (MIT), KitsuneKode/skills `context-doctor` (Apache-2.0).
On your own computer, `bash tools/install-context-skills.sh` installs everything into ~/.claude for all projects.
