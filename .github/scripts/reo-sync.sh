#!/usr/bin/env bash
# Run from a clean, disposable checkout. Never execute imported code in the publishing job.
set -euo pipefail
origin=https://github.com/MetrolistGroup/Metrolist.git
base=$(cat .github/metrolist.sha)
target=${1:?Expected a Metrolist revision}
[[ "$base" =~ ^[0-9a-f]{40}$ && "$target" =~ ^[0-9a-f]{40}$ ]]
git diff --quiet && git diff --cached --quiet || { echo 'Dirty checkout'; exit 1; }
if [[ "$base" == "$target" ]]; then
    echo 'Already current'
    exit 0
fi

git fetch --no-tags --no-recurse-submodules --depth=512 "$origin" "$target"
git merge-base --is-ancestor "$base" "$target" || {
    echo 'Cannot confirm upstream history within 512 commits. Review the recorded revision before updating.'
    exit 1
}
git diff --quiet "$base" "$target" -- .gitmodules || { echo 'Review submodule sources manually'; exit 1; }
git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
# Both snapshots omit files owned by Reo. The fork keeps these as local additions.
shared=shared/src/commonMain
android=androidApp/src/main
owned=(
    .github .githooks AGENTS.md README.md UPSTREAM.md SECURITY.md reo-rust
    "$android/res/drawable-nodpi/reo_*" "$android/res/drawable-v26/reo_*"
    "$android/res/mipmap-anydpi*/ic_launcher.xml"
    "$shared/composeResources/drawable/logo.*" "$shared/composeResources/drawable/logo_foreground.*"
    "$shared/kotlin/com/metrolist/shared/ui/screens/AboutContent.kt"
    "$shared/kotlin/com/metrolist/shared/ui/screens/AboutScreen.kt"
    "$android/kotlin/com/metrolist/android/ui/screens/settings/AboutScreen.kt"
    "$shared/kotlin/com/metrolist/shared/discord/DiscordDefaults.kt"
    "$shared/kotlin/com/metrolist/shared/ui/branding" "$android/kotlin/com/metrolist/android/reo"
)
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
snapshot() (
    set -e
    export GIT_INDEX_FILE="$scratch/index"
    git read-tree "$1"
    git rm -frq --cached --ignore-unmatch -- "${owned[@]}"
    git commit-tree "$(git write-tree)" -m "Filtered snapshot $1"
)
old=$(snapshot "$base")
new=$(snapshot "$target")
if ! git merge-tree --write-tree --merge-base="$old" HEAD "$new" > "$scratch/result"; then
    cat "$scratch/result"
    echo 'Merge stopped. Resolve the listed paths in a reviewed change.'
    exit 1
fi
tree=$(head -1 "$scratch/result")
git diff --quiet HEAD "$tree" -- "${owned[@]}" || { echo 'Reo-owned files changed'; exit 1; }
# Settings and Android integration files take non-overlapping fixes from both projects.
require() { git show "$tree:$1" | grep -F -- "$2" >/dev/null || { echo "Missing Reo integration in $1"; exit 1; }; }
require androidApp/build.gradle.kts 'com.reomusic.rust.player'
require androidApp/build.gradle.kts 'com.reomusic.app'
require "$android/res/values/colors.xml" 'name="ic_launcher_background">#000000<'
require "$shared/composeResources/values/strings.xml" '>Reo Rust Player</string>'
require "$shared/composeResources/values/strings.xml" 'name="reo_about_me"'
require "$android/kotlin/com/metrolist/android/MainActivity.kt" 'MetrolistTheme(darkTheme = true, pureBlack = true, dynamicColor = false)'
require "$shared/kotlin/com/metrolist/shared/settings/Settings.kt" 'themeMode by preference(ThemeMode.PURE_BLACK)'
require "$shared/kotlin/com/metrolist/shared/ui/theme/CommonTheme.kt" 'DefaultThemeColor = Color(0xFFC1FF53)'
require "$shared/kotlin/com/metrolist/shared/ui/settings/SharedIntegrationsScreen.kt" 'ReoDiscordHeader('
require "$shared/kotlin/com/metrolist/shared/ui/settings/PlaybackSettingsRegistration.kt" 'reoPlayback'
require "$android/kotlin/com/metrolist/android/App.kt" 'Settings.stopOnTaskClearByDefault = false'
require "$android/kotlin/com/metrolist/android/App.kt" 'ReoUpdateWorker.schedule('
require "$android/kotlin/com/metrolist/android/playback/PlaybackServiceLifetime.kt" 'RustPlayback.stopDelay'
require "$android/kotlin/com/metrolist/android/update/AppUpdateManager.kt" 'Arjun2006-pro/musicreo/releases'
require "$shared/kotlin/com/metrolist/shared/playback/SpreadShuffle.kt" 'QueuePlanner.installed'
# Keep upstream README separately and advance the marker in the same tree.
export GIT_INDEX_FILE="$scratch/final"
git read-tree "$tree"
git update-index --add --cacheinfo "100644,$(git rev-parse "$target:README.md"),UPSTREAM.md"
git update-index --add --cacheinfo "100644,$(echo "$target" | git hash-object -w --stdin),.github/metrolist.sha"
result=$(git write-tree)
unset GIT_INDEX_FILE
echo "Metrolist $base -> $target, candidate $result"
git diff --shortstat HEAD "$result"
if [[ -n "${2:-}" && "$result" != "$2" ]]; then echo 'Candidate changed'; exit 1; fi
case "${3:-plan}" in
    plan) echo "tree=$result" >> "${GITHUB_OUTPUT:?}" ;;
    build) git read-tree --reset -u "$result"
           git submodule update --init --recursive ;;
    publish)
        [[ "$GITHUB_REF" == refs/heads/main && "$(git rev-parse HEAD)" == "$GITHUB_SHA" && "$2" == "$result" ]]
        [[ "$(git ls-remote origin refs/heads/main | cut -f1)" == "$GITHUB_SHA" ]] || { echo 'main moved, retry on its latest commit'; exit 1; }
        commit=$(git commit-tree "$result" -p HEAD -m "chore: sync Metrolist ${target:0:12}" \
            -m "Upstream: https://github.com/MetrolistGroup/Metrolist/compare/$base...$target" \
            -m "Verified builds: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID")
        git push origin "$commit:refs/heads/main" ;;
    *) exit 1 ;;
esac
