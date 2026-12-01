#!/usr/bin/env bash
# Clones the upstream sources this mod integrates with into ../_references.
# Shallow single-branch clones. Repositories already present are skipped.
# See ../docs/REFERENCE-SOURCES.md for what each one is for.
#
#   ./scripts/fetch-reference-sources.sh              # branch tips
#   PIN_EXACT=1 ./scripts/fetch-reference-sources.sh  # exact commits from the doc
#   TARGET_DIR=/some/path ./scripts/fetch-reference-sources.sh
set -euo pipefail

export GIT_TERMINAL_PROMPT=0

# Ordinary git invocation. In a restricted sandbox the Windows TLS backend can fail
# with "AcquireCredentialsHandle failed: SEC_E_NO_CREDENTIALS"; if that happens, retry
# with the OpenSSL backend by setting: GIT_TLS=(-c http.sslBackend=openssl)
GIT_TLS=()

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(dirname "$script_dir")"
TARGET_DIR="${TARGET_DIR:-$(dirname "$repo_root")/_references}"
PIN_EXACT="${PIN_EXACT:-0}"

# name|url|branch|pinned commit
sources=(
  "Create|https://github.com/Creators-of-Create/Create|mc1.21.1/dev|37ea4afcfe5bf85875d4b0749798a45330070a1f"
  "Ponder|https://github.com/Creators-of-Create/Ponder|mc1.21.1/dev|43a97d70d04de90896d42939a4306aab88c3a185"
  "Flywheel|https://github.com/Engine-Room/Flywheel|1.21.1/dev|b6181168d8669210eb22ab094b000dae244da704"
  "Registrate|https://github.com/tterrag1098/Registrate|1.21.1/dev|80807a93c679acb5e99cc34e0950e6f1976ac984"
  "create_connected|https://github.com/hlysine/create_connected|main|741c951e7207db902ea18c83af9aa75870a2d833"
  "Create-Utilities-NeoForge|https://github.com/SmartStreamLabs/Create-Utilities-Unofficial-Port-|main|bfb684509f9d7504471580c56491a12dfdb1fa58"
  "create-utilities-original|https://github.com/Duqueeee/create-utilities|forge-1.20.1|71a619866634347c370a093a0dfb33f3c023c072"
  "TinyCreate|https://github.com/DFined/TinyCreate|release-1.21.1|aa84a64a15efaee677e58c7bb55ed15667615d65"
  "Tiny-Redstone|https://github.com/dannydjdk/Tiny-Redstone|1.21.1|8dfdef6d5ee92abf1d2d5e48262c8939501665a4"
  "create-propulsion-simulated|https://github.com/Propulsion-Team/create-propulsion-simulated|main|7fb1a226e09618ce96bb138ff3e5a87c3a9dae18"
  "Simulated-Project|https://github.com/Creators-of-Aeronautics/Simulated-Project|main|1080f2a98658bd4444586c5b8fd2d7776eadb4ab"
  "sable|https://github.com/ryanhcode/sable|main|9b1a3d1555d35db9fb7b1103701e7490f0a968b9"
  "sable-companion|https://github.com/ryanhcode/sable-companion|main|652ecf0e051846f3a433dd20126dd4d64ec3793a"
  "frequency-create|https://github.com/MaliceZed/frequency-create|NeoForge-1.21.1|78fc8fc4ecdca3882d058df4327bf81e1ed15a6b"
  "JustEnoughItems|https://github.com/mezz/JustEnoughItems|1.21.1|ad3a87fe797cffc502fd3cb7ee97734f45adbc37"
  "emi|https://github.com/emilyploszaj/emi|1.21|bb8caa4c6fc113df70a53717fd520c09786d2234"
)

mkdir -p "$TARGET_DIR"
echo "Target: $TARGET_DIR"
echo

failed=()
for entry in "${sources[@]}"; do
    IFS='|' read -r name url branch commit <<< "$entry"
    dest="$TARGET_DIR/$name"

    if [ -d "$dest" ]; then
        printf 'SKIP  %-30s (already present)\n' "$name"
        continue
    fi

    printf 'CLONE %-30s %s @ %s\n' "$name" "$branch" "$url"
    if ! git "${GIT_TLS[@]}" clone --depth 1 --single-branch -b "$branch" "$url" "$dest" >/dev/null 2>&1; then
        printf '  failed: %s\n' "$name" >&2
        failed+=("$name")
        continue
    fi

    if [ "$PIN_EXACT" = "1" ]; then
        # Fetching an arbitrary SHA is rejected by many servers ("not our ref"), so
        # fall back to deepening the branch and checking the commit out from history.
        if ! git -C "$dest" fetch --depth 1 origin "$commit" >/dev/null 2>&1; then
            git -C "$dest" fetch --depth 500 origin "$branch" >/dev/null 2>&1 || true
        fi
        if git -C "$dest" checkout --detach "$commit" >/dev/null 2>&1; then
            printf '  pinned to %s\n' "${commit:0:7}"
        else
            printf '  could not pin to %s; left at branch tip\n' "$commit" >&2
        fi
    fi
done

echo
if [ ${#failed[@]} -eq 0 ]; then
    echo "All sources ready."
else
    echo "Some clones failed: ${failed[*]}" >&2
    exit 1
fi