#!/usr/bin/env bash
# context-doctor: Full audit script
# Run from project root: bash "${CLAUDE_PLUGIN_ROOT}/scripts/audit.sh"
# For lightweight PostToolUse checks, use audit-quick.sh instead
set -euo pipefail

echo "=== Context Doctor Audit ==="
echo ""

# Check 1: CLAUDE.md line count
if [ -f CLAUDE.md ]; then
  lines=$(wc -l < CLAUDE.md)
  if [ "$lines" -gt 50 ]; then
    echo "WARNING: CLAUDE.md is $lines lines (recommended: <50)"
  else
    echo "OK: CLAUDE.md is $lines lines"
  fi
else
  echo "INFO: No CLAUDE.md found"
fi

# Check 2: @import validation
echo ""
if [ -f CLAUDE.md ]; then
  broken=0
  while IFS= read -r ref; do
    path="${ref#@}"
    path="${path/#\~/$HOME}"
    if [ ! -f "$path" ]; then
      echo "BROKEN: @import '$ref' points to missing file"
      broken=$((broken + 1))
    fi
  done < <(grep -oE '@[^[:space:]]+\.(md|txt|json)' CLAUDE.md 2>/dev/null || true)
  if [ "$broken" -eq 0 ]; then
    echo "OK: All @imports resolve (or no @imports found)"
  fi
fi

# Check 3: .context/ gitignore check
echo ""
if [ -f .gitignore ]; then
  if grep -q '\.context' .gitignore 2>/dev/null; then
    echo "OK: .context/ is gitignored"
  else
    echo "MISSING: .context/ is not in .gitignore"
  fi
else
  echo "INFO: No .gitignore found"
fi

# Check 4: Count AGENTS.md files
echo ""
agents_files=$(find . -name 'AGENTS.md' -not -path './.git/*' -not -path './.claude/*' -not -path '*/node_modules/*' -not -path '*worktree*' 2>/dev/null)
agents_count=$(echo "$agents_files" | grep -c '.' 2>/dev/null || echo "0")
echo "INFO: Found $agents_count AGENTS.md files"
if [ "$agents_count" -gt 0 ]; then
  echo "$agents_files" | while read -r f; do
    lines=$(wc -l < "$f")
    echo "  $f ($lines lines)"
  done
fi

# Check 5: .claude/rules/ check
echo ""
if [ -d .claude/rules ]; then
  rules_count=$(find .claude/rules -name '*.md' 2>/dev/null | wc -l)
  echo "INFO: Found $rules_count path-scoped rules in .claude/rules/"
  # Check for rules missing paths: frontmatter
  find .claude/rules -name '*.md' 2>/dev/null | while read -r f; do
    if ! grep -q 'paths:' "$f" 2>/dev/null; then
      echo "  WARNING: $f has no 'paths:' frontmatter (loads globally)"
    fi
  done
else
  echo "INFO: No .claude/rules/ directory found"
fi

# Check 6: Duplication detection
echo ""
echo "=== Duplication Check ==="
# Look for common duplicated phrases across AGENTS.md files
keywords=("stub" "scaffold" "placeholder" "not yet" "demo" "showcase")
for kw in "${keywords[@]}"; do
  matches=$(find . -name 'AGENTS.md' -not -path './.git/*' -not -path '*/node_modules/*' -not -path './.claude/*' -not -path '*worktree*' -exec grep -li "$kw" {} \; 2>/dev/null || true)
  count=$(echo "$matches" | grep -c '.' 2>/dev/null || echo "0")
  if [ "$count" -gt 1 ]; then
    echo "DUPLICATE: '$kw' appears in $count AGENTS.md files:"
    echo "$matches" | sed 's/^/  /'
  fi
done

# Check 7: docs/ structure
echo ""
echo "=== Documentation Structure ==="
if [ -d docs ]; then
  doc_count=$(find docs -name '*.md' 2>/dev/null | wc -l)
  echo "INFO: Found $doc_count markdown files in docs/"
  find docs -name '*.md' -maxdepth 2 2>/dev/null | while read -r f; do
    lines=$(wc -l < "$f")
    echo "  $f ($lines lines)"
  done
else
  echo "INFO: No docs/ directory found"
fi

echo ""
echo "=== Audit Complete ==="
