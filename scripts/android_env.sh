# Sourced by the Android scripts. Sets ADB and EMULATOR for Windows (Git Bash)
# or Linux, and finds a JDK for Gradle when none is on the PATH.

SDK="$HOME/Android/Sdk"
EXE=""
[ -f "$SDK/platform-tools/adb.exe" ] && EXE=".exe"
ADB="$SDK/platform-tools/adb$EXE"
EMULATOR="$SDK/emulator/emulator$EXE"

if [ ! -f "$ADB" ]; then
  echo "ERROR: adb not found in $SDK/platform-tools. Install the Android SDK there."
  exit 1
fi

if [ -z "$JAVA_HOME" ] && ! command -v java >/dev/null && [ -d "$HOME/tools/jdk17" ]; then
  export JAVA_HOME="$HOME/tools/jdk17"
fi
