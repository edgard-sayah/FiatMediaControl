#!/usr/bin/env bash
set -euo pipefail
mkdir -p smoke-evidence/migration
# Simulate the original throwaway signing key, without depending on expiring v1 artifacts.
SDK_SIGNER="$ANDROID_HOME/build-tools/35.0.0/apksigner"
keytool -genkeypair -keystore /tmp/fiat-old-test.jks -storepass android -keypass android \
  -alias androiddebugkey -dname 'CN=Migration test' -keyalg RSA -validity 2 -noprompt
"$SDK_SIGNER" sign --ks /tmp/fiat-old-test.jks --ks-pass pass:android --key-pass pass:android \
  --out /tmp/fiat-old-test.apk apk/app-debug.apk
adb install /tmp/fiat-old-test.apk
cat > smoke-evidence/migration/expected.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<map>
  <string name="adapter">AA:BB:CC:11:22:33</string>
  <boolean name="reconnect" value="false" />
  <boolean name="background" value="true" />
  <boolean name="logging" value="true" />
  <boolean name="insecure" value="true" />
  <boolean name="repeat" value="false" />
  <int name="delay" value="600" />
  <int name="interval" value="200" />
  <string name="filter">06284000</string>
  <string name="commands">ATZ&#10;ATI&#10;ATE0&#10;ATL1&#10;ATH1&#10;ATS1&#10;ATCAF0&#10;ATPBE00A&#10;ATM0&#10;ATTPB&#10;ATCRA06284000&#10;ATMA</string>
  <string name="map_RIGHT_MIDDLE">PLAY_PAUSE</string>
  <string name="map_VOICE">MUTE</string>
</map>
EOF
adb shell "run-as com.fiatmediacontrol sh -c 'mkdir -p shared_prefs; cat > shared_prefs/fiat.xml'" < smoke-evidence/migration/expected.xml
pwsh -NoProfile -File scripts/Upgrade-FiatMediaControl.ps1 -Apk apk/app-debug.apk \
  -BackupDirectory smoke-evidence/migration/backups -AllowSigningKeyMigration | tee smoke-evidence/migration/result.txt
adb exec-out run-as com.fiatmediacontrol cat shared_prefs/fiat.xml > smoke-evidence/migration/restored.xml
python3 - <<'PY'
import xml.etree.ElementTree as ET
def values(path):
    return {e.attrib['name']: (e.tag, e.attrib.get('value', e.text)) for e in ET.parse(path).getroot()}
assert values('smoke-evidence/migration/expected.xml') == values('smoke-evidence/migration/restored.xml')
print('All original preference values preserved across signing-key migration')
PY
# A second normal update must retain the same preferences without any reinstall.
pwsh -NoProfile -File scripts/Upgrade-FiatMediaControl.ps1 -Apk apk/app-debug.apk \
  -BackupDirectory smoke-evidence/migration/backups | tee smoke-evidence/migration/normal-update.txt
