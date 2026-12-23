#!/usr/bin/env bash
# Tests for tv-setup, and for budget-check.sh against a TV, against a fake TV: fake-bin/ holds an adb, ip, ping
# and gh that act out one TV whose state is files in $FAKE_TV, and log every call (and a sleep that hardly waits).
# No TV needed.
#
# Usage: ./test/tv-setup/run.sh
set -uo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SCRIPT="$HERE/../../tv-setup"
BUDGET="$HERE/../../budget-check.sh"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
export PATH="$HERE/fake-bin:$PATH" ADB=adb SWEEP_WAIT=0
unset TV_MAC TV_SUBNET

passed=0; failed=0
MAC=02:00:00:aa:bb:cc

# fresh_tv: a TV at 10.0.0.5 with the Shell installed and the vendor home screen enabled, in the neighbour table.
fresh_tv() {
  export FAKE_TV="$WORK/tv-$((passed + failed))"
  rm -rf "$FAKE_TV"; mkdir -p "$FAKE_TV"
  export XDG_STATE_HOME="$FAKE_TV/state"  # where budget-check.sh keeps which install it warmed up
  printf 'package:%s\n' com.google.android.tvlauncher lab.shell lab.shell.prototype org.jellyfin.androidtv > "$FAKE_TV/packages"
  : > "$FAKE_TV/disabled"; : > "$FAKE_TV/calls"
  echo "10.0.0.5 dev eth0 lladdr $MAC REACHABLE" > "$FAKE_TV/neigh"
  echo "1.1.1.1 via 10.0.0.1 dev eth0 src 10.0.0.42 uid 1000" > "$FAKE_TV/route"
  echo speed > "$FAKE_TV/compiled"
  cp "$HERE/../budget-check/fixtures/gfxinfo-smooth.txt" "$FAKE_TV/gfxinfo"
  cp "$HERE/../budget-check/fixtures/meminfo-36mb.txt" "$FAKE_TV/meminfo"
}

# no_shell: the TV has no Shell (only the prototype)
no_shell() { grep -vx package:lab.shell "$FAKE_TV/packages" > "$FAKE_TV/p"; mv "$FAKE_TV/p" "$FAKE_TV/packages"; }

# run [ARG...]: runs tv-setup, setting $out and $code
run() { out="$(cd "$WORK" && "$SCRIPT" "$@" 2>&1 </dev/null)"; code=$?; }

# The checks of one test add up in $problems; done_test NAME passes it if there are none.
problems=""
want_code() { [ "$code" = "$1" ] || problems+="  exit $code, wanted $1"$'\n'; }
want_out() { grep -qF -- "$1" <<<"$out" || problems+="  output lacks: $1"$'\n'; }
want_call() { grep -qF -- "$1" "$FAKE_TV/calls" || problems+="  no call: $1"$'\n'; }
want_no_call() { ! grep -qF -- "$1" "$FAKE_TV/calls" || problems+="  unwanted call: $1"$'\n'; }
done_test() {
  if [ -z "$problems" ]; then passed=$((passed + 1)); echo "ok   $1"
  else failed=$((failed + 1)); echo "FAIL $1"; printf '%s' "$problems"; sed 's/^/  | /' <<<"$out"
    sed 's/^/  > /' "$FAKE_TV/calls"; fi
  problems=""
}

fresh_tv; run 10.0.0.5
want_code 0; want_out "TV at 10.0.0.5"
want_call "adb connect 10.0.0.5:5555"
want_no_call "install -r"
done_test "a TV with the Shell installed is set up without reinstalling"

fresh_tv; run --release
want_code 2; want_out "<ip>"; want_out "see ./tv-setup --help"; want_no_call "adb"
done_test "with no TV given it says how to give one"

fresh_tv; run 10.0.0.5 10.0.0.6
want_code 2; want_out "One TV at a time"; want_no_call "adb"
done_test "one TV at a time"

for bad in "--frobnicate" "--mac" "--apk"; do
  fresh_tv; run 10.0.0.5 $bad
  want_code 2; want_no_call "adb"
  done_test "a usage problem is exit 2, as in budget-check.sh: $bad"
done

fresh_tv; run --help
want_code 0; want_out "Usage: ./tv-setup"; want_out "Environment: ADB"; want_out "SMART_TV_REPO"; want_out "SWEEP_WAIT"
grep -q "set -euo" <<<"$out" && problems+="  help runs past the header"$'\n'
done_test "--help prints the whole header, and only the header"

fresh_tv; run --mac 02:00:00:AA:BB:CC
want_code 0; want_out "TV at 10.0.0.5"; want_no_call "ping"
done_test "a TV in the neighbour table is found by its MAC, in any case"

fresh_tv; : > "$FAKE_TV/neigh"; echo "10.0.0.7 dev eth0 lladdr $MAC REACHABLE" > "$FAKE_TV/neigh-after-sweep"
run --mac $MAC --subnet 10.0.0
want_code 0; want_out "TV at 10.0.0.7"; want_call "ping 10.0.0.254"; want_call "adb connect 10.0.0.7:5555"
done_test "a TV not in the neighbour table is found by pinging the subnet"

fresh_tv; : > "$FAKE_TV/neigh"
run --mac $MAC --subnet 10.0.0
want_code 2; want_out "TV ($MAC) not found on 10.0.0.0/24"
done_test "a TV that isn't on the subnet isn't found"

fresh_tv; : > "$FAKE_TV/neigh"; echo "10.0.0.7 dev eth0 lladdr $MAC REACHABLE" > "$FAKE_TV/neigh-after-sweep"
run --mac $MAC
want_code 0; want_out "TV at 10.0.0.7"; want_call "ping 10.0.0.1"; want_call "ping 10.0.0.254"
done_test "a TV not in the neighbour table, with no subnet given, is found by pinging the laptop's own /24"

fresh_tv; : > "$FAKE_TV/neigh"; echo "10.0.1.7 dev eth0 lladdr $MAC REACHABLE" > "$FAKE_TV/neigh-after-sweep"
run --mac $MAC --subnet 10.0.1
want_code 0; want_out "TV at 10.0.1.7"; want_call "ping 10.0.1.254"; want_no_call "ping 10.0.0."
done_test "--subnet sweeps that subnet instead of the laptop's own"

fresh_tv; : > "$FAKE_TV/neigh"; : > "$FAKE_TV/route"
run --mac $MAC
want_code 2; want_out "give --subnet"; want_no_call "ping"
done_test "a MAC not in the neighbour table, with no subnet given and no route of the laptop's own, asks for one"

fresh_tv; touch "$FAKE_TV/offline"
run 10.0.0.5
want_code 2; want_out "TV at 10.0.0.5 doesn't answer ADB (asleep or offline?)"; want_no_call "am start"
done_test "a TV that doesn't answer ADB says so"

# Installing the Shell
fresh_tv; no_shell
run 10.0.0.5
want_code 0; want_call "gh release download --repo jkrit02/smart-tv --pattern smart-tv-*.apk"
want_call "install -r "; want_call "/smart-tv-9.9.9.apk"
want_call "shell cmd package compile -m speed -f lab.shell"; want_call "shell am start -n lab.shell/.MainActivity"
done_test "a TV without the Shell (only the prototype) gets the latest release, compiled ahead of time and launched"

for n in 0 2; do
  fresh_tv; echo $n > "$FAKE_TV/release-apks"; run 10.0.0.5 --release
  want_code 1; want_out "should have one smart-tv-*.apk, and it has $n"; want_no_call "install -r"
  done_test "a release with $n APKs on it isn't installed"
done

fresh_tv; run 10.0.0.5 --release
want_code 0; want_call "gh release download"; want_call "install -r "; want_call "compile -m speed -f lab.shell"
done_test "--release installs the latest release over the Shell there is"

fresh_tv; echo apk > "$WORK/mine.apk"
run 10.0.0.5 --apk mine.apk
want_code 0; want_call "install -r $WORK/mine.apk"; want_no_call "gh "; want_call "compile -m speed"
done_test "--apk installs that APK"

fresh_tv; run 10.0.0.5 --apk nowhere.apk
want_code 2; want_out "nowhere.apk"; want_no_call "adb"
done_test "--apk of a file that isn't there fails before touching the TV"

fresh_tv; run 10.0.0.5 --apk mine.apk --build
want_code 2; want_no_call "adb"
done_test "one APK at a time: --apk, --build or --release"

fresh_tv; run 10.0.0.5
want_call "shell am start -n lab.shell/.MainActivity"; want_no_call "compile"
done_test "the Shell is launched even when nothing is installed"

fresh_tv; echo package:com.google.android.tvlauncher > "$FAKE_TV/disabled"; run 10.0.0.5
want_code 0; want_call "shell am start -a android.intent.action.MAIN -c android.intent.category.HOME"; want_no_call "am start -n"
done_test "a Shell that is the home screen is launched as one, so that Home doesn't open a second"

fresh_tv; echo speed-profile > "$FAKE_TV/compiled"; run 10.0.0.5
want_code 0; want_no_call "install"; want_call "shell cmd package compile -m speed -f lab.shell"
done_test "a Shell already there but not compiled ahead of time is compiled, without reinstalling"

fresh_tv; touch "$FAKE_TV/wont-start"; run 10.0.0.5 --replace-home
want_code 1; want_out "The Shell didn't start"; want_out "does not exist"; want_no_call "disable-user"; want_no_call "set-home-activity"
done_test "a Shell that won't start says why, and the TV keeps its own home screen"

fresh_tv; touch "$FAKE_TV/crashes"; run 10.0.0.5 --replace-home
want_code 1; want_out "doesn't keep running"; want_no_call "disable-user"; want_no_call "set-home-activity"
done_test "with a Shell that keeps crashing the TV keeps its own home screen"

fresh_tv; touch "$FAKE_TV/rescue"; run 10.0.0.5 --replace-home
want_code 1; want_out "doesn't keep running"; want_no_call "disable-user"; want_no_call "set-home-activity"
done_test "with a Shell that has given up starting, and shows its rescue screen, the TV keeps its own home screen"

# run_answering REPLY [ARG...]: runs tv-setup with REPLY typed in, setting $out and $code
run_answering() { local reply="$1"; shift; out="$(cd "$WORK" && "$SCRIPT" "$@" 2>&1 <<<"$reply")"; code=$?; }

fresh_tv; touch "$FAKE_TV/signed-otherwise"
run_answering n 10.0.0.5 --release
want_code 1; want_out "signed with another key"; want_out "its Home tiles"
want_no_call "uninstall"
done_test "a Shell signed otherwise is left alone unless uninstalling it is agreed to"

fresh_tv; touch "$FAKE_TV/signed-otherwise"
run_answering y 10.0.0.5 --release
want_code 0; want_call "uninstall lab.shell"; want_call "compile -m speed"
grep -n "" "$FAKE_TV/calls" | grep -E "uninstall|install -r" | tail -1 | grep -q "install -r" || problems+="  no install after the uninstall"$'\n'
done_test "a Shell signed otherwise is uninstalled when agreed to, and the new one installed"

fresh_tv; touch "$FAKE_TV/newer"
run_answering n 10.0.0.5 --release
want_code 1; want_out "a later version"; want_out "its Home tiles"; want_no_call "uninstall"
done_test "a later Shell (a release, over which a build on a laptop is older) is left alone unless uninstalling it is agreed to"

fresh_tv; touch "$FAKE_TV/newer"
run_answering y 10.0.0.5 --release
want_code 0; want_call "uninstall lab.shell"; want_call "compile -m speed"
done_test "a later Shell is uninstalled when agreed to, and the older one installed"

# Its own updates (ADR-0007)
fresh_tv; run 10.0.0.5
want_code 0; want_out "The Shell may install its own updates"
want_call "shell appops set lab.shell REQUEST_INSTALL_PACKAGES allow"
want_out "The Shell comes back by itself after an update"; want_call "shell appops set lab.shell SYSTEM_ALERT_WINDOW allow"
done_test "the Shell is allowed to install its own updates, and to come back after one"

fresh_tv; touch "$FAKE_TV/may-install" "$FAKE_TV/may-return"; run 10.0.0.5
want_code 0; want_out "The Shell may install its own updates"; want_no_call "appops set lab.shell REQUEST_INSTALL_PACKAGES"; want_no_call "appops set lab.shell SYSTEM_ALERT_WINDOW"
done_test "a Shell already allowed to install its own updates, and to come back after one, isn't given either again, which would restart it"

fresh_tv; touch "$FAKE_TV/signed-otherwise"
run_answering y 10.0.0.5 --release
want_code 0; want_out "The Shell may install its own updates"
[ -e "$FAKE_TV/may-install" ] || problems+="  not allowed after the uninstall"$'\n'
done_test "a Shell uninstalled and installed again is allowed to install its own updates again"

fresh_tv; touch "$FAKE_TV/no-appops"; run 10.0.0.5
want_code 0; want_out "WARNING: the TV didn't let the Shell install its own updates"
want_out "WARNING: after an update, press Home to get back to the Shell"
done_test "a TV that won't let the Shell install updates is warned of, and set up all the same"

# The home screen
OURS=lab.shell/lab.shell.tv.HomeButtonService
services_are() { [ "$(cat "$FAKE_TV/services" 2>/dev/null)" = "$1" ] || problems+="  services: $(cat "$FAKE_TV/services" 2>/dev/null)"$'\n'; }
fresh_tv; run 10.0.0.5
want_code 0; want_out "The Home button opens the Shell"; services_are $OURS
want_no_call "disable-user"; want_no_call "set-home-activity"
run 10.0.0.5 --undo
want_code 0; services_are ""; want_out "Home opens com.google.android.tvlauncher again"
done_test "the Home button opens the Shell while the TV keeps its own home screen, and --undo gives it back"

fresh_tv; echo a.b/.Reader:c.d/.Keys > "$FAKE_TV/services"; run 10.0.0.5; services_are a.b/.Reader:c.d/.Keys:$OURS
run 10.0.0.5; services_are a.b/.Reader:c.d/.Keys:$OURS
run 10.0.0.5 --undo; services_are a.b/.Reader:c.d/.Keys
done_test "other Apps' accessibility services stay on"

fresh_tv; touch "$FAKE_TV/no-services"; run 10.0.0.5
want_code 0; want_out "WARNING: the TV didn't let the Home button be set up"; want_no_call "disable-user"
done_test "a TV that won't have the service says so"

fresh_tv; echo package:com.google.android.tvlauncher > "$FAKE_TV/disabled"; run 10.0.0.5
want_code 0; want_out "Home opens the Shell"; want_no_call "enabled_accessibility_services $OURS"; want_no_call "pm enable"
done_test "a TV set up before, its vendor home screen turned off, stays as it is"

fresh_tv; run 10.0.0.5 --replace-home
want_code 0; want_call "shell pm disable-user --user 0 com.google.android.tvlauncher"; want_out "Home opens the Shell"
done_test "the vendor home screen is disabled, so Home opens the Shell"

fresh_tv; printf 'package:%s\n' com.google.android.apps.tv.launcherx lab.shell > "$FAKE_TV/packages"
run 10.0.0.5 --replace-home
want_code 0; want_call "shell pm disable-user --user 0 com.google.android.apps.tv.launcherx"; want_out "Home opens the Shell"
done_test "Google TV's vendor home screen is disabled too"

fresh_tv; echo package:com.google.android.tvlauncher > "$FAKE_TV/disabled"
run 10.0.0.5 --replace-home
want_code 0; want_no_call "disable-user"; want_out "Home opens the Shell"
done_test "a vendor home screen already disabled is left as it is"

fresh_tv; echo package:com.google.android.tvlauncher > "$FAKE_TV/disabled"
run 10.0.0.5 --undo
want_code 0; want_call "shell pm enable com.google.android.tvlauncher"; want_call "-c android.intent.category.HOME"
want_out "Home opens com.google.android.tvlauncher"
want_no_call "install"; want_no_call "lab.shell/.MainActivity"
done_test "--undo re-enables the vendor home screen and goes Home to it, leaving the Shell installed"

fresh_tv; touch "$FAKE_TV/home-can-be-chosen"; run 10.0.0.5 --replace-home
want_code 0; want_no_call "disable-user"; want_out "Home opens the Shell"
grep -q "turned off" <<<"$out" && problems+="  says the vendor's is turned off"$'\n'
run 10.0.0.5 --undo
want_code 0; want_out "Home opens com.google.android.tvlauncher again"
done_test "where the Shell can be chosen as the home screen nothing is disabled, and --undo chooses the vendor's again"

fresh_tv; echo package:com.example.home >> "$FAKE_TV/packages"; run 10.0.0.5 --replace-home
want_code 0; want_out "WARNING: Home opens com.example.home"; want_call "pm enable com.google.android.tvlauncher"
[ -s "$FAKE_TV/disabled" ] && problems+="  left something disabled"$'\n'
done_test "when Home still doesn't open the Shell, what was disabled is enabled again"

fresh_tv; run 10.0.0.5 --undo
want_code 0; want_no_call "pm enable"; want_out "The vendor home screen isn't disabled"
done_test "--undo with the vendor home screen not disabled changes nothing"

for bad in "--undo --replace-home" "--undo --release" "--undo --build" "--standalone" "--backend http://h:1"; do
  fresh_tv; run 10.0.0.5 $bad
  want_code 2; want_no_call "adb"
  done_test "a usage problem is exit 2, before touching the TV: $bad"
done

# budget-check.sh finds the TV the same way
budget() { out="$(cd "$WORK" && "$BUDGET" "$@" 2>&1 </dev/null)"; code=$?; }

fresh_tv; budget --runs 1
want_code 2; want_out "<ip>"; want_no_call "adb"
done_test "budget-check.sh with no TV given says how to give one"

fresh_tv; : > "$FAKE_TV/neigh"; budget --mac $MAC --subnet 10.0.0
want_code 2; want_out "TV ($MAC) not found on 10.0.0.0/24"; want_call "ping 10.0.0.1"
done_test "budget-check.sh finds the TV by its MAC and subnet"

fresh_tv; : > "$FAKE_TV/neigh"; echo "10.0.0.7 dev eth0 lladdr $MAC REACHABLE" > "$FAKE_TV/neigh-after-sweep"
budget --mac $MAC --runs 1
want_code 0; want_out "TV at 10.0.0.7"; want_call "ping 10.0.0.254"
done_test "budget-check.sh, with no subnet given, sweeps the laptop's own /24 too"

fresh_tv; budget 10.0.0.5 10.0.0.6
want_code 2; want_out "One TV at a time"; want_out "see ./budget-check.sh --help"; want_no_call "adb"
done_test "budget-check.sh takes one TV at a time"

fresh_tv; budget --help
want_code 0; want_out "Usage: ./budget-check.sh"; want_out "Exit: 0 within budget"; want_out "XDG_STATE_HOME"
grep -q "set -euo" <<<"$out" && problems+="  help runs past the header"$'\n'
done_test "budget-check.sh --help prints the whole header, and only the header"

fresh_tv; budget 10.0.0.5 --runs 1
want_code 0; want_out "Warm-up run"; want_out "WITHIN BUDGET"; want_out "Compiled as: speed"
[ -e "$XDG_STATE_HOME/smart-tv/budget-check-FAKESERIAL" ] || problems+="  no warm-up marker for FAKESERIAL"$'\n'
budget 10.0.0.5 --runs 1
want_code 0; grep -q "Warm-up run" <<<"$out" && problems+="  a second warm-up of the same install"$'\n'
done_test "budget-check.sh measures the installed Shell, warming up once per install of it on each TV"

fresh_tv; echo package:com.google.android.tvlauncher > "$FAKE_TV/disabled"
out="$(cd "$WORK" && OUT="$FAKE_TV/out" "$BUDGET" 10.0.0.5 --runs 1 2>&1)"; code=$?
want_code 0; want_call "am force-stop lab.shell"
want_call "shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME"; want_no_call "lab.shell/.MainActivity"
done_test "budget-check.sh starts a Shell that is the home screen as one"

fresh_tv; : > "$FAKE_TV/serial"; budget --mac 02:00:00:AA:BB:CC --runs 1
want_code 0; [ -e "$XDG_STATE_HOME/smart-tv/budget-check-020000aabbcc" ] || problems+="  no warm-up marker by the MAC"$'\n'
budget 10.0.0.5 --runs 1
want_code 0; [ -e "$XDG_STATE_HOME/smart-tv/budget-check-10005" ] || problems+="  no warm-up marker by the IP"$'\n'
done_test "budget-check.sh keeps the warm-up of a TV with no serial number by its MAC, or else its IP"

fresh_tv; echo verify > "$FAKE_TV/compiled"; budget 10.0.0.5 --runs 1
want_out "isn't fully compiled ahead of time"; want_out "./tv-setup compiles it"
done_test "budget-check.sh warns of a Shell not compiled ahead of time, which tv-setup compiles"

fresh_tv; no_shell; budget 10.0.0.5
want_code 2; want_out "TV at 10.0.0.5"; want_out "./tv-setup installs it"
done_test "budget-check.sh finds the TV by its IP, and says tv-setup installs a Shell that isn't there"

echo "$passed passed, $failed failed"
[ $failed = 0 ]
