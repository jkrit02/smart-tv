#!/usr/bin/env bash
# On-TV budget check (ADR-0004): find the TV (as tv-setup does), then for each run
# force-stop and restart the installed Shell, reset its frame stats, walk a fixed D-pad sequence
# over the Home tiles while sampling PSS, and judge the result against the budget:
#   late (janky) frames <= 10%, p50 < 10 ms, p90 < 16.7 ms, PSS <= 120 MB.
# The first launch after an install compiles shaders and is not counted: one unmeasured warm-up
# run happens whenever the installed APK changed since the last check (or with --warm-up).
# It measures whatever Shell is installed; it never installs one (see tv-setup).
#
# Usage: ./budget-check.sh <tv> [--runs N] [--warm-up]
#        ./budget-check.sh evaluate RUN_DIR...   (judge captured runs; no TV needed)
#   <tv>       the TV's IP, or --mac MAC [--subnet A.B.C] to find it by its MAC address, pinging
#              A.B.C.1-254 first if it isn't in the neighbour table yet (by default the laptop's own /24)
#   --runs     measured runs, default 3; late/p50/p90/p99 are judged on the median run
#   --warm-up  force the unmeasured warm-up run even if the APK hasn't changed
# Exit: 0 within budget, 1 over budget, 2 TV/ADB/usage problem (as tv-setup), 3 a run measured nothing useful.
# Each run's raw gfxinfo.txt / meminfo.txt are kept in a directory printed at the end.
# Environment: ADB (the adb to use), OUT (the directory for the raw output, default a new one in TMPDIR),
# MIN_FRAMES (fewer frames than this make a run invalid, default 50), SWEEP_WAIT (seconds to wait for the
# ping sweep, default 3), XDG_STATE_HOME (where which install was warmed up is kept, default ~/.local/state).
set -euo pipefail
PACKAGE="lab.shell"
. "$(dirname "$0")/lib/find-tv.sh"

# parse_run RUN_DIR -> "frames late p50 p90 p99 pss_kb"
parse_run() {
  local g="$1/gfxinfo.txt" m="$1/meminfo.txt"
  local frames late p50 p90 p99 pss
  frames=$(sed -n 's/^ *Total frames rendered: \([0-9]*\).*/\1/p' "$g" | head -1)
  late=$(sed -n 's/^ *Janky frames: [0-9]* (\([0-9.]*\)%).*/\1/p' "$g" | head -1)
  # Anchored so the "50th gpu percentile" lines (bogus on this TV: 4950 ms) never match.
  p50=$(sed -n 's/^ *50th percentile: \([0-9]*\)ms.*/\1/p' "$g" | head -1)
  p90=$(sed -n 's/^ *90th percentile: \([0-9]*\)ms.*/\1/p' "$g" | head -1)
  p99=$(sed -n 's/^ *99th percentile: \([0-9]*\)ms.*/\1/p' "$g" | head -1)
  pss=$(awk '/TOTAL PSS:/ { if ($3 > max) max = $3 } END { print max + 0 }' "$m")
  echo "$frames $late $p50 $p90 $p99 $pss"
}

# evaluate RUN_DIR... -> prints each run and the verdict; exit 0 within budget, 1 over, 3 invalid.
# Late %, p50, p90 and p99 are judged on their median across runs (single runs drift: the
# prototype saw 4-7% late between identical runs); PSS on the peak of every sample of every run.
evaluate() {
  local d n=0 rows="" frames late p50 p90 p99 pss
  for d in "$@"; do
    n=$((n + 1))
    read -r frames late p50 p90 p99 pss <<<"$(parse_run "$d")"
    if [ -z "$p99" ]; then
      echo "INVALID: run $n has no frame stats in $d/gfxinfo.txt (was the Shell running?)"; return 3
    fi
    if [ "$frames" -lt "${MIN_FRAMES:-50}" ]; then
      echo "INVALID: run $n rendered only $frames frames (< ${MIN_FRAMES:-50}); the D-pad walk animated almost nothing"
      return 3
    fi
    awk -v n="$n" -v f="$frames" -v l="$late" -v a="$p50" -v b="$p90" -v c="$p99" -v p="$pss" 'BEGIN {
      printf "run %d: %d frames, late %.2f%%, p50 %d ms, p90 %d ms, p99 %d ms, PSS max %.1f MB\n", n, f, l, a, b, c, p / 1024 }'
    rows+="$late $p50 $p90 $p99 $pss"$'\n'
  done
  [ "$n" -gt 0 ] || { echo "usage: $0 evaluate RUN_DIR..." >&2; return 2; }
  printf '%s' "$rows" | awk -v n="$n" '
    function median(col,   i, j, t, v) {
      for (i = 1; i <= n; i++) v[i] = cell[i, col]
      for (i = 2; i <= n; i++) for (j = i; j > 1 && v[j - 1] > v[j]; j--) { t = v[j]; v[j] = v[j - 1]; v[j - 1] = t }
      return n % 2 ? v[(n + 1) / 2] : (v[n / 2] + v[n / 2 + 1]) / 2
    }
    { for (c = 1; c <= 5; c++) cell[NR, c] = $c + 0; if ($5 + 0 > p) p = $5 + 0 }
    END {
      l = median(1); a = median(2); b = median(3); c = median(4)
      printf "median of %d runs: late %.2f%%, p50 %g ms, p90 %g ms, p99 %g ms; PSS peak %.1f MB\n", n, l, a, b, c, p / 1024
      if (l > 10)         over = over sprintf("  late frames %.2f%% > 10%%\n", l)
      if (a >= 10)        over = over sprintf("  p50 %g ms >= 10 ms\n", a)
      if (b >= 16.7)      over = over sprintf("  p90 %g ms >= 16.7 ms\n", b)
      if (p > 120 * 1024) over = over sprintf("  PSS %.1f MB > 120 MB\n", p / 1024)
      if (over == "") { print "WITHIN BUDGET"; exit 0 }
      printf "OVER BUDGET:\n%s", over; exit 1
    }'
}

# The fixed D-pad walk (22 RIGHT, 21 LEFT), sent in ONE adb shell so presses are evenly spaced:
# a fresh start focuses the Sidebar's Home; RIGHT x3 / LEFT x3 crosses the Home tiles and back to
# the Sidebar, three times: 18 presses, ~25 s, since each `input keyevent` takes about a second to
# start on this TV. Every press moves focus with 3 or more tiles; it stays off UP/DOWN because on
# the Sidebar those choose another Section. Sampling PSS meanwhile was checked not to skew frame times.
KEYS='for r in 1 2 3; do for k in 22 22 22 21 21 21; do input keyevent $k; sleep 0.4; done; done'

tv() { "$ADB" -s "$S" shell "$@"; }

# measure RUN_DIR: restart the Shell, reset frame stats, walk the D-pad while sampling PSS.
measure() {
  local d="$1" sampler
  mkdir -p "$d"; : > "$d/meminfo.txt"
  tv am start -S -W -n "$PACKAGE/.MainActivity" >/dev/null
  sleep 5  # settle: prewarm and the first home-document fetch
  tv dumpsys gfxinfo "$PACKAGE" reset >/dev/null
  ( while [ ! -e "$d/.stop" ]; do tv dumpsys meminfo "$PACKAGE" >> "$d/meminfo.txt" 2>/dev/null || true; sleep 1; done ) &
  sampler=$!
  tv "$KEYS"
  sleep 1  # let the last focus animation finish
  touch "$d/.stop"; wait "$sampler" || true; rm -f "$d/.stop"
  tv dumpsys gfxinfo "$PACKAGE" > "$d/gfxinfo.txt"
}

live() {
  local runs=3 force_warmup=0
  while [ $# -gt 0 ]; do
    if tv_argument "$@"; then shift "$TV_SHIFT"; continue; fi
    case "$1" in
      --runs) [ $# -gt 1 ] || usage_error "--runs needs a number"; runs="$2"; shift 2 ;;
      --runs=*) runs="${1#--runs=}"; shift ;;
      --warm-up) force_warmup=1; shift ;;
      -h|--help) show_help; exit 0 ;;
      *) usage_error "Unknown option: $1" ;;
    esac
  done
  need_tv
  case "$runs" in ''|*[!0-9]*|0) usage_error "--runs must be a positive number" ;; esac

  find_tv || exit 2
  echo "TV at $TV"
  local installed
  installed=$(tv dumpsys package "$PACKAGE" | sed -n 's/^ *lastUpdateTime=//p' | head -1)
  [ -n "$installed" ] || { echo "$PACKAGE is not installed on the TV (./tv-setup installs it)" >&2; exit 2; }
  echo "Shell installed $installed"
  # Interpreted, the Shell runs ~4x more late frames than compiled ahead of time.
  local compiled
  compiled=$(compiled_as)
  echo "Compiled as: ${compiled:-unknown}"
  [ "$compiled" = speed ] || echo "WARNING: the Shell isn't fully compiled ahead of time (./tv-setup compiles it), so this measures it at its slowest" >&2

  local out="${OUT:-$(mktemp -d "${TMPDIR:-/tmp}/budget-check.XXXXXX")}"
  # Kept per TV, by its serial number: its IP may change, and it may have been found by either. A TV without
  # one is known by its MAC if it was found by it, else by its IP.
  local tv_key
  tv_key=$(tv getprop ro.serialno | tr -cd '[:alnum:]')
  [ -n "$tv_key" ] || tv_key=$(tr '[:upper:]' '[:lower:]' <<<"${TV_MAC:-$TV}" | tr -cd '[:alnum:]')
  local marker="${XDG_STATE_HOME:-$HOME/.local/state}/smart-tv/budget-check-$tv_key"
  if [ "$force_warmup" = 1 ] || [ "$(cat "$marker" 2>/dev/null)" != "$installed" ]; then
    echo "Warm-up run (first launch since this install compiles shaders; not counted)..."
    measure "$out/warm-up"
    mkdir -p "$(dirname "$marker")"; echo "$installed" > "$marker"
  fi

  local dirs=() i
  for i in $(seq 1 "$runs"); do
    echo "Measured run $i of $runs..."
    measure "$out/run-$i"; dirs+=("$out/run-$i")
  done
  echo "Raw output: $out"
  local code=0
  evaluate "${dirs[@]}" || code=$?
  exit "$code"
}

case "${1:-}" in
  evaluate) shift; evaluate "$@" ;;
  *) live "$@" ;;
esac
