# Finding the TV, for tv-setup and budget-check.sh (sourced, not run). A TV's IP is usually dynamic and its MAC
# is not, so it's given by either: its IP, or --mac MAC, looked up in the neighbour table, after a ping sweep of
# --subnet A.B.C (by default the laptop's own /24) if it isn't there yet. Nothing about a TV is built in.
#   tv_argument "$@"  takes a TV argument (--mac MAC, --subnet A.B.C or the IP) off the front, if $1 is one
#   need_tv           fails with a usage error unless a TV was given
#   find_tv           sets TV (its IP) and S (its ADB serial), or says why not and returns 1
#   compiled_as       how the Shell ($PACKAGE) on the TV is compiled: speed, speed-profile, verify, ...
#   home_opens        the package that the Home button opens on the TV
#   start_shell       starts the Shell ($PACKAGE) as the Home button would, with any options for am start
#   usage_error MSG   says MSG and exits 2, the code both scripts give for a TV, ADB or usage problem
#   show_help         prints the script's leading comment block
# Reads ADB (default: adb on the PATH, else ~/android-dev/sdk/platform-tools/adb) and SWEEP_WAIT (seconds to
# wait for the ping sweep's answers, default 3).

ADB="${ADB:-$(command -v adb || echo "$HOME/android-dev/sdk/platform-tools/adb")}"
TV_IP="" TV_MAC="" TV_SUBNET="" TV_SHIFT=0

usage_error() { echo "$1 (see ./$(basename "$0") --help)" >&2; exit 2; }

show_help() { awk 'NR == 1 { next } /^#/ { sub(/^# ?/, ""); print; next } { exit }' "$0"; }

# tv_argument "$@": when $1 is a TV argument, takes it (and its value) into TV_IP, TV_MAC or TV_SUBNET, sets
# TV_SHIFT to how many arguments it took and returns 0; returns 1 for anything else that starts with -.
tv_argument() {
  case "$1" in
    --mac) [ $# -gt 1 ] || usage_error "--mac needs the MAC address of the TV"; TV_MAC="$2"; TV_SHIFT=2 ;;
    --subnet) [ $# -gt 1 ] || usage_error "--subnet needs the first three parts of an address, e.g. 192.168.1"
              TV_SUBNET="$2"; TV_SHIFT=2 ;;
    -*) return 1 ;;
    *) [ -z "$TV_IP" ] || usage_error "One TV at a time: $TV_IP or $1?"; TV_IP="$1"; TV_SHIFT=1 ;;
  esac
}

need_tv() { [ -n "$TV_IP$TV_MAC" ] || usage_error "Which TV? Give its <ip>, or --mac <mac> [--subnet a.b.c]"; }

ip_of_tv() { ip neigh | awk -v m="$(tr '[:upper:]' '[:lower:]' <<<"$TV_MAC")" 'tolower($5)==m && $NF!="FAILED" {print $1; exit}'; }

# own_subnet: the first three parts of the laptop's address on its default route (192.168.1 for 192.168.1.20),
# the /24 the TV is most likely on; nothing if it has no default route.
own_subnet() {
  ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9]*\.[0-9]*\.[0-9]*\)\.[0-9]*.*/\1/p' | head -1
}

find_tv() {
  if [ -n "$TV_IP" ]; then
    TV="$TV_IP"
  else
    TV=$(ip_of_tv || true)
    if [ -z "$TV" ]; then  # warm the neighbour table with a ping sweep, then look again
      local subnet="${TV_SUBNET:-$(own_subnet)}" i
      if [ -z "$subnet" ]; then
        echo "TV ($TV_MAC) isn't in the neighbour table, and this laptop has no default route to sweep the subnet of; give --subnet (e.g. --subnet 192.168.1)" >&2
        return 1
      fi
      for i in $(seq 1 254); do (ping -c1 -W1 "$subnet.$i" >/dev/null 2>&1 &); done
      sleep "${SWEEP_WAIT:-3}"
      TV=$(ip_of_tv || true)
      if [ -z "$TV" ]; then
        if [ -n "$TV_SUBNET" ]; then echo "TV ($TV_MAC) not found on $subnet.0/24. Is it on and awake?" >&2
        else echo "TV ($TV_MAC) not found on $subnet.0/24, this laptop's own (--subnet to look on another). Is it on and awake?" >&2; fi
        return 1
      fi
    fi
  fi
  S="$TV:5555"
  "$ADB" connect "$S" >/dev/null
  "$ADB" -s "$S" get-state >/dev/null 2>&1 || { echo "TV at $TV doesn't answer ADB (asleep or offline?)" >&2; return 1; }
}

compiled_as() {
  "$ADB" -s "$S" shell dumpsys package dexopt | tr -d '\r' |
    awk -v p="[$PACKAGE]" '$1 == p { f = 1; next } f && /status=/ { sub(/.*status=/, ""); sub(/\].*/, ""); print; exit }'
}

home_opens() {
  "$ADB" -s "$S" shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME |
    tr -d '\r' | tail -1 | sed 's,/.*,,'
}

# Android keeps a home screen apart from other Apps: where the Shell is the home screen, one started by its name stays open beside
# the one Home opens, and takes twice the memory.
start_shell() {
  if [ "$(home_opens)" = "$PACKAGE" ]; then
    "$ADB" -s "$S" shell am start "$@" -a android.intent.action.MAIN -c android.intent.category.HOME
  else "$ADB" -s "$S" shell am start "$@" -n "$PACKAGE/.MainActivity"; fi
}
