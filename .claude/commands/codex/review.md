---
description: Review current code changes using OpenAI Codex CLI
---

Use Codex CLI to perform an independent code review of the current project.

Execute:

!`codex review --uncommitted`

Analyze the output returned by Codex.

Present the findings ordered by severity:
1. Critical bugs
2. High severity issues
3. Medium severity issues
4. Low severity issues

For every finding, include:
- File and line number.
- Description of the problem.
- Why it is a problem.
- Suggested solution.

Do not modify any files. This command is strictly for reviewing code.

If Codex reports no findings, explicitly say so.
