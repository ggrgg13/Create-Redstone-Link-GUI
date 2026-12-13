#!/usr/bin/env bash
# Downloads the optional mods the audit gametests need into run/mods.
#
# run/mods is gitignored, so a fresh checkout has none of these jars and both audit gametests
# (TinyCreateAuditGameTests, SableAuditGameTests) no-op. That is deliberate - it keeps CI green -
# but it also means the rules they guard are only checked when someone installs the mods. This
# script is that step, made repeatable and checksum-verified. Same pins as the PowerShell script.
#
# Sable is pinned to 1.2.2 on purpose: the 2.x line declares neoforge [21.1.228,) and FML refuses
# to load it against this project's neo_version (21.1.219). 1.2.2 is the newest 1.21.1 build that
# accepts 21.1.219, and it bundles the same sable-companion 1.6.0, so the API SableHelper reflects
# on is identical. Revisit when neo_version moves (ROADMAP REL-01 tracks the pin).
#
# Usage:
#   ./scripts/fetch-test-mods.sh [target-dir]
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(dirname "$script_dir")"
target="${1:-$repo_root/run/mods}"

mkdir -p "$target"
echo "Target: $target"

# name | file | url | sha1
mods=(
  "Sable 1.2.2|sable-neoforge-1.21.1-1.2.2.jar|https://cdn.modrinth.com/data/T9PomCSv/versions/3FMsUjO4/sable-neoforge-1.21.1-1.2.2.jar|c5ecd3fcf60a31d84112c708abe29e341b2d1b73"
  "TinyCreate 1.3.1|tinycreate_mc_1.21.1-1.3.1.jar|https://cdn.modrinth.com/data/3YYD9Onk/versions/8NCkQJN5/tinycreate_mc_1.21.1-1.3.1.jar|a1186ea64c075548ed10b7166d26481d48489c9c"
  "Tiny Redstone 6.1.6|tinyredstone-1.21.1-6.1.6.jar|https://cdn.modrinth.com/data/ThvCqQMh/versions/WMiFY8q7/tinyredstone-1.21.1-6.1.6.jar|c78ec4ce697f97eccee41643030a239410965a3f"
  "Frequency Create 0.2.1|frequency-1.21.1-neoforge-0.2.1.jar|https://cdn.modrinth.com/data/RgoFrYci/versions/EliWlXoD/frequency-1.21.1-neoforge-0.2.1.jar|c236b577b709546afc53bdbea313aca6bae1ae5c"
)

failed=0
for entry in "${mods[@]}"; do
    IFS='|' read -r name file url sha1 <<< "$entry"
    out="$target/$file"
    if [ -f "$out" ]; then
        echo "SKIP  $name - already present"
        continue
    fi
    echo "GET   $name"
    curl -fsSL "$url" -o "$out"
    actual="$(sha1sum "$out" | cut -d' ' -f1)"
    if [ "$actual" != "$sha1" ]; then
        rm -f "$out"
        echo "FAIL  $name - checksum mismatch (expected $sha1, got $actual); file removed"
        failed=$((failed + 1))
    else
        echo "OK    $name"
    fi
done

if [ "$failed" -gt 0 ]; then
    echo "error: $failed download(s) failed" >&2
    exit 1
fi

echo
echo "Audit gametests will now execute instead of no-oping. Run:"
echo "  ./gradlew runGameTestServer"
echo "Look for \"[AUD-01]\" and \"[TST-06]\" lines; both name what they found."
