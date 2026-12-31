# SleekBoard v0.18.9 — release notes

Deep perf pass. The lag was real, found it:

- Correction scan was the lag: checking learned words for saved
  misspellings scanned the whole dictionary (with a sort per word)
  once per learned word, per keystroke. Measured 29ms/call on a
  desktop JVM with 200 learned words; now 0.33ms (~90x). Suspect
  results cached, cheap rejects first, length-bucket scan.
- Learned-data writes (dictionary/bigrams/clips) no longer
  invalidate colors/config/flag caches every word; parsed
  dictionary/learned-at/bigrams/blocked/emails cached instead of
  re-split + copied per keystroke (learned-at was O(n^2)).
- No per-keystroke field IPC for email fragment / calculator
  (tracked locally, calculator gated to numeric typing), no regex
  compiles in typing paths, weights only for real candidates.
- Draw/touch: zero-alloc normal tap commit, primitive glide trail,
  squared-distance hit test, cached density/upper-labels/suggestion
  index, label fit reused during press animation, smaller anim
  dirty rects, reused invalidate/watchdog/flush objects, buzz
  effect cached.
- Build is no longer debuggable (that disables runtime
  optimizations on-device).
- Installs over v0.18.8, same signer, settings/dictionary/emails
  kept, no INTERNET permission. All 92 settings kept.
