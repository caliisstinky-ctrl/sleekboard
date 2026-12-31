#!/usr/bin/env bash
# SleekBoard setup: no sudo, no network, no secrets.
set -euo pipefail
cd "$(dirname "$0")"
cat <<'MSG'
Next steps:
  1. Install JDK 17 + Android SDK (build-tools 34.0.0, platform android-34).
  2. Put Poppins Regular at app/src/main/assets/fonts/poppins_regular.ttf
     (OFL license text is included; font binary is not in the repo).
  3. Test:  bash scripts/test-root-tools.sh
  4. Build: bash scripts/build-manual.sh
MSG
