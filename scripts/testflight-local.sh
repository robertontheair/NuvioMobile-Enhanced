#!/usr/bin/env bash
# Total Eclipse: build the iOS app on this Mac and upload it to TestFlight (about 25 minutes,
# versus 2+ hours on GitHub's hosted runner). Signing uses the Apple account signed in to Xcode
# (team B2Z256T95E, MR3 Management Inc); no keys are stored anywhere.
#
#   scripts/testflight-local.sh            # build and upload
#   scripts/testflight-local.sh --no-upload   # build and export an .ipa to build/testflight/ only
#   scripts/testflight-local.sh --device      # Release build signed for this Mac's devices (for measuring)
#
# Steps: unsigned Release archive → ad-hoc sign the app with its entitlements (so the shared
# iCloud store survives; Xcode won't ad-hoc sign a target with iCloud itself) → exportArchive with
# automatic (cloud) signing → upload. The version is MARKETING_VERSION without its "-beta…"
# suffix (TestFlight needs numbers only); the build number is the UTC date and time as
# yyDDDHHmm (year, day of year, time), so it always increases, whichever Mac or CI made it.
# Version.xcconfig is put back afterwards.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd -P)"
cd "$root"
upload=true
method=app-store-connect
[[ "${1:-}" == "--no-upload" ]] && upload=false
if [[ "${1:-}" == "--device" ]]; then upload=false; method=debugging; fi

export JAVA_HOME="${JAVA_HOME:-$(mise where java 2>/dev/null || true)}"
export NUVIO_IOS_DISTRIBUTION=full
out="$root/build/testflight"
archive="$out/TotalEclipse.xcarchive"
mkdir -p "$out"

version_file="iosApp/Configuration/Version.xcconfig"
cp "$version_file" "$out/Version.xcconfig.orig"
restore() { cp "$out/Version.xcconfig.orig" "$root/$version_file"; }
trap restore EXIT

marketing=$(sed -nE 's/^MARKETING_VERSION=([0-9]+(\.[0-9]+){0,2}).*/\1/p' "$version_file")
build=$(date -u +%y%j%H%M)
sed -i '' -E "s/^MARKETING_VERSION=.*/MARKETING_VERSION=${marketing}/; s/^CURRENT_PROJECT_VERSION=.*/CURRENT_PROJECT_VERSION=${build}/" "$version_file"
echo "==> Total Eclipse ${marketing} (${build})"

./scripts/prepare-ios-dependencies.sh

echo "==> Archive (Release, unsigned)"
rm -rf "$archive"
# Memory: Gradle and the Kotlin/Native compiler each ask for 12 GB, and the release link's
# optimizer ran out of heap on a 24 GB Mac. As upstream's release build: compiler in its own
# process, and the three heaviest optimizer passes off. Idle Gradle daemons are stopped first.
./gradlew --stop >/dev/null 2>&1 || true
env \
    "ORG_GRADLE_PROJECT_kotlin.native.disableCompilerDaemon=true" \
    "ORG_GRADLE_PROJECT_nuvio.ios.releaseDisablePhases=DevirtualizationAnalysis,Devirtualization,RemoveRedundantCallsToStaticInitializersPhase" \
xcodebuild archive \
    -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release \
    -destination 'generic/platform=iOS' -archivePath "$archive" \
    -derivedDataPath build/ios-derived-release \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= \
    > "$out/archive.log" 2>&1 || { tail -40 "$out/archive.log"; exit 1; }

# App Store Connect rejects builds that reference private API (ITMS-90338). Catch the ones
# that have bitten this app before uploading.
for symbol in _CCCryptorGCMEncrypt _CCCryptorGCMDecrypt _CCCryptorGCMFinal _CCCryptorGCMAddAAD; do
    if nm -u "$(find "$archive/Products/Applications" -maxdepth 1 -name '*.app' | head -1)/Total Eclipse" 2>/dev/null | grep -qx "$symbol"; then
        echo "Private API $symbol is referenced; App Store Connect would reject this build" >&2
        exit 1
    fi
done

echo "==> Embed entitlements"
app=$(find "$archive/Products/Applications" -maxdepth 1 -name '*.app' | head -1)
# A framework whose Info.plist states a lower minimum iOS than its binary was built for is
# rejected at upload ("does not support the minimum OS Version"; onnxruntime says 13.0 for a
# 16.1 binary). State the binary's own minimum.
find "$app/Frameworks" -maxdepth 1 -name '*.framework' 2>/dev/null | while IFS= read -r framework; do
    binary="$framework/$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$framework/Info.plist" 2>/dev/null)"
    [[ -f "$binary" ]] || continue
    minos=$(vtool -show-build "$binary" 2>/dev/null | awk '/minos/ { print $2; exit }')
    [[ -n "$minos" ]] || continue
    /usr/libexec/PlistBuddy -c "Set :MinimumOSVersion $minos" "$framework/Info.plist" 2>/dev/null \
        || /usr/libexec/PlistBuddy -c "Add :MinimumOSVersion string $minos" "$framework/Info.plist"
done
sed 's/$(TeamIdentifierPrefix)/B2Z256T95E./' iosApp/iosApp/iosApp.entitlements > "$out/app.entitlements"
codesign --force --deep --sign - --timestamp=none --entitlements "$out/app.entitlements" "$app"
# Nested frameworks (MPV / FFmpeg) must not keep that ad-hoc signature: App Store Connect rejects
# them. Unsigned, the export signs them with the distribution certificate.
find "$app/Frameworks" "$app/PlugIns" -maxdepth 1 \( -name '*.framework' -o -name '*.dylib' -o -name '*.appex' \) 2>/dev/null \
    | while IFS= read -r nested; do codesign --remove-signature "$nested"; done
codesign -d --entitlements :- "$app" 2>/dev/null | grep -q "B2Z256T95E.org.radiorob.hometv" \
    || { echo "The archived app has no iCloud key-value store entitlement" >&2; exit 1; }

destination=upload
$upload || destination=export
cat > "$out/ExportOptions.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>method</key><string>${method}</string>
  <key>destination</key><string>${destination}</string>
  <key>signingStyle</key><string>automatic</string>
  <key>teamID</key><string>B2Z256T95E</string>
  <key>manageAppVersionAndBuildNumber</key><false/>
  <key>uploadSymbols</key><true/>
</dict></plist>
PLIST

echo "==> Export (${destination})"
rm -rf "$out/export"
# Total Eclipse: sign in with the App Store Connect API key when it's on this Mac, so the upload
# doesn't depend on Xcode's Apple Account staying signed in. The key ID and issuer come from
# ASC_KEY_ID / ASC_ISSUER_ID or ~/.appstoreconnect/testflight.env (kept off the repo).
[[ -f "$HOME/.appstoreconnect/testflight.env" ]] && source "$HOME/.appstoreconnect/testflight.env"
asc_key_id="${ASC_KEY_ID:-}"
asc_issuer="${ASC_ISSUER_ID:-}"
asc_key="$HOME/.appstoreconnect/private_keys/AuthKey_${asc_key_id}.p8"
auth=()
if [[ -n "$asc_key_id" && -n "$asc_issuer" && -f "$asc_key" ]]; then
    auth=(-authenticationKeyPath "$asc_key" -authenticationKeyID "$asc_key_id" -authenticationKeyIssuerID "$asc_issuer")
fi
xcodebuild -exportArchive -archivePath "$archive" -exportOptionsPlist "$out/ExportOptions.plist" \
    -exportPath "$out/export" -allowProvisioningUpdates "${auth[@]}" \
    > "$out/export.log" 2>&1 || { tail -40 "$out/export.log"; exit 1; }

if $upload; then
    echo "==> Uploaded Total Eclipse ${marketing} (${build}). TestFlight shows it after Apple's processing (usually 5–15 minutes)."
else
    echo "==> Exported $(ls "$out/export"/*.ipa)"
fi
