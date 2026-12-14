#!/usr/bin/env bash
# Fast DEV fix loop for KS ZipExtractor (desktop-only: macOS locally, macOS + Windows in CI).
#
#   scripts/dev-loop.sh [mac]        test what changed and install the DEV app on this Mac
#   scripts/dev-loop.sh --all-tests  run every test before building
#   scripts/dev-loop.sh --plan       print what would run without running it
#   scripts/dev-loop.sh --ci [<run>] download the CI DEV build for HEAD (or <run>), verify SHA256SUMS, install
set -euo pipefail
cd "$(dirname "$0")/.."

plan_only= all_tests= asked="" ci= ci_run=
for arg in "$@"; do
    case "$arg" in
        mac) asked="mac" ;;
        --all-tests) all_tests=1 ;;
        --plan) plan_only=1 ;;
        --ci) ci=1 ;;
        [0-9]*) [[ -n "$ci" ]] || { sed -n '2,8p' "$0" >&2; exit 2; }; ci_run=$arg ;;
        *) sed -n '2,8p' "$0" >&2; exit 2 ;;
    esac
done

base="${KS_BASE:-origin/dev}"
changed="$( { git diff --name-only "$base" -- 2>/dev/null; git ls-files --others --exclude-standard; } | sort -u)"

shared_tests= mac= windows=
everything() { shared_tests=1 mac=1; }
while IFS= read -r file; do
    case "$file" in
        "" | *.md | specs/* | .github/* | .claude/* | scripts/*) ;;
        shared/src/*Test/*) shared_tests=1 ;;
        shared/src/*) shared_tests=1 mac=1 ;;
        desktop/mac/*) mac=1 ;;
        desktop/windows/*) windows=1 ;;
        *) everything ;;
    esac
done <<< "$changed"
if [[ -n "$all_tests" ]]; then shared_tests=1; fi
if [[ -n "$ci" ]]; then shared_tests= windows= mac=1; fi
if [[ -n "$asked" ]]; then mac=1; fi

tests=()
[[ -z "$shared_tests" ]] || tests+=(":shared:desktopTest" ":shared:check")

skipped=()
[[ -z "$windows" ]] || skipped+=("Windows: built and checked via CI or testing-windows")

echo "Tests:   ${tests[*]:-none affected}"
echo "Install: $([[ -z "$mac" ]] && printf 'none' || printf 'mac')"
for reason in ${skipped[@]+"${skipped[@]}"}; do echo "Skipped: $reason"; done
[[ -z "$plan_only" ]] || exit 0

forget_app() {
    [[ -d "$1" ]] || return 0
    /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister \
        -u "$PWD/$1" 2> /dev/null || true
    rm -rf "$1"
}

install_mac() {
    local app_name="KS ZipExtractor DEV.app"
    local home="${HOME:?HOME is not set}"
    [[ "$home" == /Users/* && "$home" != *".."* ]] || { echo "unexpected HOME: $home" >&2; return 1; }
    local dest="$home/Applications/aiDevTest"
    local installed="$dest/$app_name" previous="build/dev-loop/previous"
    [[ "$dest" == "$home/Applications/aiDevTest" && "$dest" != "/Applications"* && "$dest" != *".."* ]] || { echo "bad destination: $dest" >&2; return 1; }
    [[ "$installed" == "$dest/$app_name" ]] || { echo "bad target: $installed" >&2; return 1; }
    mkdir -p -- "$dest"
    local running="$installed/Contents/MacOS/"
    [[ "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$1/Contents/Info.plist")" == com.ks.zipextractor.dev ]] ||
        { echo "Not the DEV app: $1" >&2; return 1; }
    if pgrep -f "$running" > /dev/null; then
        osascript -e 'tell application id "com.ks.zipextractor.dev" to quit' || true
        for _ in 1 2 3 4 5 6 7 8 9 10; do pgrep -f "$running" > /dev/null || break; sleep 0.5; done
        ! pgrep -f "$running" > /dev/null || { echo "KS ZipExtractor DEV is still running: quit it and run again." >&2; return 1; }
    fi
    rm -rf "$previous"
    mkdir -p "$previous"
    if [[ -e "$installed" || -L "$installed" ]]; then
        [[ -d "$installed" && ! -L "$installed" && "$(dirname -- "$installed")" == "$dest" && "$(basename -- "$installed")" == "$app_name" ]] ||
            { echo "refusing to remove $installed" >&2; return 1; }
        mv "$installed" "$previous/" || return 1
    fi
    if ! ditto "$1" "$installed"; then
        rm -rf "$installed"
        [[ ! -d "$previous/$app_name" ]] || mv "$previous/$app_name" "$installed"
        return 1
    fi
    xattr -dr com.apple.quarantine "$installed" 2>/dev/null || true
    forget_app "$previous/$app_name"
    [[ "$1" != desktop/mac/build/* ]] || forget_app "$1"
    [[ -z "${2:-}" ]] || open "$installed"
}

start=$SECONDS
phase() { echo "== $1 ($((SECONDS - start))s so far)"; }

if [[ -n "$ci" ]]; then
    if [[ -z "$ci_run" ]]; then
        ci_run="$(gh run list --workflow release.yml --branch dev --event workflow_dispatch \
            --commit "$(git rev-parse HEAD)" --limit 1 --json databaseId --jq '.[0].databaseId // empty')"
        [[ -n "$ci_run" ]] || { echo "No CI DEV build of this commit." >&2; exit 1; }
    fi
    phase "Waiting for CI DEV build $ci_run"
    gh run watch "$ci_run" --exit-status > /dev/null
    dir="build/dev-loop/ci/$ci_run"
    if [[ ! -d "$dir" ]]; then
        phase "Download"
        rm -rf "$dir.part"
        gh run download "$ci_run" --name dev-release-files --dir "$dir.part"
        mv "$dir.part" "$dir"
    fi
    phase "Checksums"
    (cd "$dir/files" && shasum -a 256 -c ../meta/SHA256SUMS > /dev/null)
    dmg="$(find "$dir/files" -name 'ks-zipextractor-dev-*-macos-arm64.dmg' | head -n 1)"
    [[ -n "$dmg" ]] && grep -qF "$(basename "$dmg")" "$dir/meta/SHA256SUMS" || { echo "Missing verified macOS dmg." >&2; exit 1; }
    phase "Install"
    mount="$dir/mount"
    mkdir -p "$mount"
    hdiutil attach -nobrowse -readonly -mountpoint "$mount" "$dmg" > /dev/null
    failed=0
    install_mac "$mount/KS ZipExtractor DEV.app" 1 || failed=1
    hdiutil detach "$mount" > /dev/null
    [[ $failed -eq 0 ]] || exit 1
    phase "Done"
    exit 0
fi

if ((${#tests[@]})); then
    phase "Tests"
    ./gradlew -q "${tests[@]}"
fi

if [[ -z "$mac" ]]; then
    phase "Nothing to install"
    exit 0
fi

tag="$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || echo 'v0.1.0')"
version="${tag#v}"
dev_version="$version-dev+$(git rev-parse --short=7 HEAD)"
[[ -z "$(git status --porcelain)" ]] || dev_version="${dev_version}local"
props=("-PksVariant=dev" "-PksDevVersion=$dev_version")

phase "Build $dev_version"
./gradlew -q :desktop:mac:createDistributable "${props[@]}"

phase "Install"
install_mac "desktop/mac/build/compose/binaries/main/app/KS ZipExtractor DEV.app" ""
phase "Done"
