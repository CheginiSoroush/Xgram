# state/backup — Xgram state backup branch

Purpose: survive full sandbox wipes with the project's master state document.

Policy (decided 2026-12-25, replacing the old token-shard scheme):
- **No credentials on this branch.** The previous `state/backup` shipped the PAT split into
  3 base64 shards; that branch was lost in the repo-rename cleanup, and re-seeding shards
  into a public repo was judged a standing risk. The working PAT lives only at
  `/home/z/my-project/xgram-token.txt` on the sandbox (that path survives wipes).
- `PROJECT_STATE.md` here is the master state file with every live credential redacted
  (bot token, api id/hash, PAT references).
- Restore: run `RESTORE_XGRAM.sh` (reads the PAT from the local token file, clones
  CheginiSoroush/Xgram, resets to origin/main, prints the post-wipe follow-ups).
