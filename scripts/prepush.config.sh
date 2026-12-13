# This app's settings for scripts/prepush.sh:
# runs ks-suite-check, EN/HI localization check, and shared + desktop unit/UI tests + Detekt checks.
KOTLIN_PATHS='(\.kts?$|^gradle/|^(shared|desktop)/|^specs/|^scripts/|(^|/)(en|hi)\.json$|^ks-utility$)'
KOTLIN_CMDS=(
  "node ks-utility/typescript/tools/suite-check.mjs . --rehearsal"
  "node ks-utility/typescript/tools/lang.mjs check shared/src/commonMain/lang"
  "./gradlew --console=plain :shared:desktopTest :shared:check :desktop:mac:compileKotlin :desktop:windows:compileKotlin"
)
TAURI_PATHS='^$'
TAURI_CMDS=()
TS_PATHS='^$'
TS_CMDS=()
