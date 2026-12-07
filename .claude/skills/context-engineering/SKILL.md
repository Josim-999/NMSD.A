---
name: context-engineering
description: Keep the context window small and sharp in long sessions, so work does not degrade or get lost when the chat is summarized. Use it in every long or multi-step task (coding, research, agents): budget the window, read narrowly, trim tool output, hand bulky work to subagents, keep state in files, and compact before the window is full. Also use it to review what an LLM feature puts in its own prompt.
---

# Context engineering (merged from 5 public skills, rewritten)

Core idea: a small amount of relevant context beats a large amount of loosely relevant context. Long windows lose
attention, and the middle of the window gets the least attention. Most agent failures are context failures.

## 1. Budget before you load
- Estimate first: about 4 characters per token. Check a file's size (`wc -c`) before reading it whole.
- Keep a rough split: stable instructions and tools first (they get cached), then working notes, then current
  task data, and always leave room for the answer (10-15%).
- Treat the window as full at 70-80%, not 100%. Compacting near the limit loses goals and constraints.

## 2. Load narrowly (progressive disclosure)
- Start with a listing (tree, `grep -l`, Glob), not file contents. Read only the line ranges you need (offset/limit).
- Search first (grep, Glob), then read. Pick the best 5-10 hits rather than 100 marginal ones.
- Skills and docs: keep only their names and one-line descriptions in mind, and open the full text only when needed.

## 3. Trim tool output at the boundary
- Never dump raw output into the chat: pipe through `head`, `tail -n 40`, `grep -A5 error`, `jq '.field'`,
  `--quiet`, `| wc -l`.
- Output over about 2,000 tokens goes to a file (in the scratchpad), with a one-line summary and the path; use grep on the file later.
- Keep errors from the last few turns in full while debugging. Old, superseded outputs can be forgotten once their
  key fact is written down.
- Do not re-read a file you just edited, and do not repeat searches whose answer you already have.

## 4. Isolate bulky work in subagents (only when the user allows subagents)
- A subagent's main value is a clean, separate context. Give it the instructions, not your whole history, and ask
  for a short, structured answer.
- Worth it only for broad searches or 3+ independent subtasks. Cap at 3-5 workers, because more adds cost
  (multi-agent runs can use about 15x the tokens).
- Shared state goes in files, not in paraphrased messages (the "telephone game" loses detail).

## 5. Keep state outside the window
- Long tasks: keep a plan or notes file (goal, constraints, decisions with reasons, done/next, key paths and values)
  and re-read it after any summary or context reset. A note in a file survives compaction; a fact buried in an old turn does not.
- Memory is for decisions, conventions and open questions, not for things you can recompute (file contents, test output).

## 6. Compact, don't truncate
When summarizing, write a factual state document, not a story. Keep these sections:
- **Intent and constraints**: the user's goal, their rules, and their exact words where they matter.
- **Files changed**: each path and what changed (function names).
- **Decisions made**, each with its reason.
- **Facts found**: paths, IDs, error text, numbers, verbatim.
- **Tried and failed.**
- **Current state**: tests, versions, what is pushed.
- **Next step.**

Drop dead-end exploration, full file contents (keep the path and what you learned) and tool mechanics. Keep
identifiers and code verbatim. Check numbers and paths in the summary against the source, because summaries invent
details. Losses compound across repeated summaries, so protect the early constraints.

## 7. Cache-friendly prompts (when building LLM apps)
- Put stable content first, in the same bytes every time: system prompt, then tools, then examples. Put history
  next, and the current query and dynamic data last.
- No timestamps, request IDs or user names in the system prompt; one changed byte breaks the cache from that point on.
- Put dynamic context in late messages (for example system-reminder style blocks), not in the system prompt.
- Load narrow toolsets per task and defer rarely used tool schemas.

## 8. Reviewing an LLM feature's context
1. List every part of the assembled request in window order, with its tokens, whether it is static or dynamic, and its owner.
2. For each part, ask:
   - Does it earn its tokens? Prove it by removing it on real cases.
   - Is it in the right form (summary, excerpt or reference rather than a raw dump)?
   - Is it in the right place (must-win rules at the start, volatile data late, nothing critical in the middle)?
   - Does it contradict another part? Contradictions are the usual reason instructions get ignored.
3. Set a per-part token ceiling that sums under the limit at p95, including room for the output, and name the code
   that enforces it.
4. Check every cut with a re-run of the evals or golden cases.
5. Anti-patterns:
   - Loading everything "to be safe".
   - "Shorten everything" without choosing what matters.
   - Retrieval with a fixed k instead of a relevance cutoff.
   - A budget with no point that enforces it.

## Sources (for attribution)
- nimadorostkar/Claude-Skills-collection: context-engineering (MIT).
- muratcankoylan/Agent-Skills-for-Context-Engineering: context-optimization, context-compression,
  filesystem-context, multi-agent-patterns (MIT).
- mohitagw15856/pm-claude-skills: context-engineering-review (MIT).
- borghei/Claude-Skills: context-engine (MIT + Commons Clause, so not for resale).
- claude89757/claude-code-context-skills: cc-learn patterns (README says MIT; no licence file).

This file is a rewritten digest, not a verbatim copy.
