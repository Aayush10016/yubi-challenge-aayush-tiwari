# Submission and freeze protocol

Deadline supplied by the candidate: **6 December 2026, 17:00 IST** (11:30 UTC). The official PDF states Sunday, 17:00 IST but does not print a calendar date.

The candidate also reports a Google Form submission channel. Its URL and field schema were not supplied. Do not invent a form link, coordinator identity or confirmation receipt.

Submit the following through that form and to the assigned campus coordinator as required by the campus instructions:

- Candidate: Aayush Tiwari
- Institution: VIT
- Roll identifier: 23BCE11572
- Problem: 2 - Illiquid Asset Valuation & Uncertainty Calibration
- Public repository: https://github.com/Aayush10016/yubi-challenge-aayush-tiwari
- Frozen target commit: the exact externally verified 40-character SHA provided at handoff

The final handoff is the authoritative place for the frozen SHA. Before declaring freeze, run all checks, commit, push, verify the remote branch head matches the local SHA, and verify public accessibility. Then stop committing and pushing. Do not backdate or amend the frozen commit.

## Self-referential header exception

A commit hashes the tree containing SUBMISSION.md. Replacing its header with that commit's hash creates a different commit. A parent SHA would identify an older tree and is not an honest substitute. Accordingly, SUBMISSION.md explicitly points to the externally supplied frozen SHA instead of claiming to contain its own hash. This is a disclosed exception to the PDF's literal SHA-header format. The coordinator/form must receive the actual immutable commit link and full SHA. No assertion of literal compliance with that impossible self-reference is made.

Changes requested after a freeze remain outside the submitted branch until the candidate explicitly reopens the freeze, authorizes publication and the deadline has not passed. On 4 December 2026 the candidate explicitly authorized publishing these audited improvements. The new freeze begins after the final public commit is verified and handed off. Never push after that freeze or the official cutoff.
