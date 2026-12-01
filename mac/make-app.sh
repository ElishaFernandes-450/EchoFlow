#!/bin/bash
# Builds EchoFlow.app (works on Apple Silicon and Intel Macs) and zips it.
set -euo pipefail
cd "$(dirname "$0")"

swift build -c release --arch arm64 --arch x86_64
BIN="$(swift build -c release --arch arm64 --arch x86_64 --show-bin-path)/EchoFlow"

APP="EchoFlow.app"
rm -rf "$APP" EchoFlow-Mac.zip AppIcon.iconset
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp "$BIN" "$APP/Contents/MacOS/EchoFlow"

# icon
mkdir AppIcon.iconset
for s in 16 32 128 256 512; do
  sips -z "$s" "$s" AppIcon.png --out "AppIcon.iconset/icon_${s}x${s}.png" >/dev/null
  d=$((s * 2))
  sips -z "$d" "$d" AppIcon.png --out "AppIcon.iconset/icon_${s}x${s}@2x.png" >/dev/null
done
iconutil -c icns AppIcon.iconset -o "$APP/Contents/Resources/AppIcon.icns"
rm -rf AppIcon.iconset

cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleExecutable</key><string>EchoFlow</string>
  <key>CFBundleIdentifier</key><string>app.echoflow.mac</string>
  <key>CFBundleName</key><string>EchoFlow</string>
  <key>CFBundleDisplayName</key><string>EchoFlow</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>1.0</string>
  <key>CFBundleVersion</key><string>${GITHUB_RUN_NUMBER:-1}</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>LSMinimumSystemVersion</key><string>13.0</string>
  <key>LSUIElement</key><true/>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSMicrophoneUsageDescription</key><string>EchoFlow listens to your voice so it can type what you say.</string>
  <key>NSSpeechRecognitionUsageDescription</key><string>EchoFlow turns your speech into text.</string>
</dict>
</plist>
PLIST

# ad-hoc signature (free, no Apple developer account needed)
codesign --force --deep --sign - "$APP"

ditto -c -k --keepParent "$APP" EchoFlow-Mac.zip
echo "Built $APP and EchoFlow-Mac.zip"
