#!/usr/bin/env bash
# audit-quick.sh — Lightweight audit for PostToolUse hook
# Only checks the specific file category that was just edited
# Designed to run in <2s and warn only on critical issues
set -euo pipefail

# Check if CLAUDE.md exists and is over threshold
if [ -f "CLAUDE.md" ]; then
  LINE_COUNT=$(wc -l < "CLAUDE.md")
  if [ "$LINE_COUNT" -gt 50 ]; then
    echo "⚠️  CLAUDE.md is ${LINE_COUNT} lines (target: <50). Consider running a full context audit."
  fi
fi

# Check for broken @imports in CLAUDE.md
if [ -f "CLAUDE.md" ]; then
  # Extract "@import <path>" lines without relying on PCRE grep
  while IFS= read -r IMPORT_PATH; do
    if [ -n "$IMPORT_PATH" ] && [ ! -f "$IMPORT_PATH" ]; then
      echo "❌ Broken @import in CLAUDE.md: ${IMPORT_PATH} (file not found)"
    fi
  done < <(sed -n 's/^[[:space:]]*@import[[:space:]]\+//p' "CLAUDE.md")
fi

# Quick duplicate check: count AGENTS.md files
AGENTS_COUNT=$(find . -name "AGENTS.md" -not -path "./.git/*" 2>/dev/null | wc -l)
if [ "$AGENTS_COUNT" -gt 5 ]; then
  echo "⚠️  Found ${AGENTS_COUNT} AGENTS.md files. Consider running a full context audit for duplication."
fi
