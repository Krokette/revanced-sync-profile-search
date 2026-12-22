#!/usr/bin/env bash
# Checks the resources the patches use against the real app, which CI can't have: test/check-apk.sh sync.apk
#
# The app's resource shrinker keeps the name and id of a drawable Sync doesn't use, but empties its file (<x/>).
# Such an id compiles, patches and passes a bytecode check, then crashes Sync when the drawable is shown.
# Run ./build.sh first: aapt2 comes from revanced-cli's jar in .tools/.
set -euo pipefail

[ $# -eq 1 ] || { echo "Usage: test/check-apk.sh sync.apk" >&2; exit 2; }
APK=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
[ -f "$APK" ] || { echo "$APK not found" >&2; exit 2; }
cd "$(dirname "$0")/.."

if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin/java"; else JAVA=java; fi
case "$(uname -s)" in
  MINGW* | MSYS* | CYGWIN*) AAPT2=prebuilt/windows/aapt2_64.exe ;;
  Darwin) AAPT2=prebuilt/macosx/aapt2_64 ;;
  *) AAPT2=prebuilt/linux/aapt2_64 ;;
esac
CLI=$(ls "$PWD"/.tools/revanced-cli-*-all.jar | head -1)
mkdir -p build/aapt2
(cd build/aapt2 && "$JAVA" --module jdk.jartool/sun.tools.jar.Main xf "$(cygpath -w "$CLI" 2> /dev/null || echo "$CLI")" "$AAPT2")
AAPT2=build/aapt2/$AAPT2
chmod +x "$AAPT2"
"$AAPT2" dump resources "$APK" | tr -d '\r' > build/resources.txt

failures=0
fail() { echo "FAIL $1"; failures=$((failures + 1)); }

ids=$(grep -rhoiE '0x7f[0-9a-f]{6}' extension/src patches/src | tr 'A-F' 'a-f' | sort -u)
[ -n "$ids" ] || fail "no resource id found in the sources"
for id in $ids; do
  # The resource's own lines: from its "resource <id> <type>/<name>" line to the next resource.
  entry=$(awk -v id="$id" '$1 == "resource" { on = $2 == id } $1 == "type" { on = 0 } on' build/resources.txt)
  name=$(awk 'NR == 1 { print $3 }' <<< "$entry")
  if [ -z "$name" ]; then fail "$id is not in the APK"; continue; fi
  if [[ $name != drawable/* ]]; then echo "PASS $id $name"; continue; fi
  files=$(grep -oE 'res/[^ ]+' <<< "$entry" || true)
  if [ -z "$files" ]; then fail "$id $name has no file"; continue; fi
  for file in $files; do
    root=$("$AAPT2" dump xmltree "$APK" --file "$file" 2> /dev/null | tr -d '\r' | sed -n 's/^ *E: \([^ ]*\).*/\1/p' | sed -n 1p)
    case "$root" in
      vector | selector | layer-list | shape | ripple | inset | animated-vector | animated-selector | bitmap)
        echo "PASS $id $name ($root)" ;;
      *) fail "$id $name: $file is <${root:-not XML}>, Sync would crash when showing it" ;;
    esac
  done
done

if [ "$failures" -gt 0 ]; then echo "$failures failure(s)"; exit 1; fi
echo "All resources are usable"
