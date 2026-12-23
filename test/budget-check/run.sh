#!/usr/bin/env bash
# Tests for budget-check.sh's verdict: feeds it captured `dumpsys gfxinfo` / `dumpsys meminfo` text
# (fixtures/, captured from the TV or edited copies of those captures). No TV needed.
#
# Usage: ./test/budget-check/run.sh
set -uo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SCRIPT="$HERE/../../budget-check.sh"
FIX="$HERE/fixtures"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

passed=0; failed=0

# run_dir NAME GFXINFO_FIXTURE MEMINFO_FIXTURE... -> a run directory as the live script writes it
run_dir() {
  local d="$WORK/$1" g="$2"; shift 2
  mkdir -p "$d"; cp "$FIX/$g" "$d/gfxinfo.txt"; : > "$d/meminfo.txt"
  for m in "$@"; do cat "$FIX/$m" >> "$d/meminfo.txt"; done
  echo "$d"
}

# check NAME EXPECTED_EXIT EXPECTED_SUBSTRING... -- RUN_DIR...
check() {
  local name="$1" want="$2"; shift 2
  local expect=()
  while [ "$1" != "--" ]; do expect+=("$1"); shift; done; shift
  local out code
  out="$("$SCRIPT" evaluate "$@" 2>&1)"; code=$?
  local ok=1
  [ "$code" = "$want" ] || { ok=0; echo "  exit $code, wanted $want"; }
  for e in "${expect[@]}"; do
    grep -qF -- "$e" <<<"$out" || { ok=0; echo "  output lacks: $e"; }
  done
  if [ $ok = 1 ]; then passed=$((passed+1)); echo "ok   $name"
  else failed=$((failed+1)); echo "FAIL $name"; sed 's/^/  | /' <<<"$out"; fi
}

check "a smooth, lean run is within budget" 0 \
  "226 frames" "late 4.42%" "p50 8 ms" "p90 14 ms" "p99 48 ms" "PSS max 35.7 MB" "WITHIN BUDGET" \
  -- "$(run_dir smooth gfxinfo-smooth.txt meminfo-36mb.txt)"

check "the captured janky run is over budget on late frames and p90 only" 1 \
  "103 frames" "late 24.27%" "p90 36 ms" "OVER BUDGET" "late frames 24.27% > 10%" "p90 36 ms >= 16.7 ms" \
  -- "$(run_dir janky gfxinfo-janky.txt meminfo-36mb.txt)"
out="$("$SCRIPT" evaluate "$WORK/janky" 2>&1 || true)"
if grep -qE 'p50 [0-9]+ ms >=|PSS .* >' <<<"$out"; then
  failed=$((failed+1)); echo "FAIL the captured janky run does not blame p50 or PSS"; sed 's/^/  | /' <<<"$out"
else passed=$((passed+1)); echo "ok   the captured janky run does not blame p50 or PSS"; fi

# edited NAME LATE% P50 P90 PSS_KB -> run dir: the smooth capture with these numbers swapped in
edited() {
  local d="$WORK/$1"; mkdir -p "$d"
  sed -e "s/^Janky frames: .*/Janky frames: 10 ($2%)/" -e "s/^50th percentile: .*/50th percentile: $3ms/" \
      -e "s/^90th percentile: .*/90th percentile: $4ms/" "$FIX/gfxinfo-smooth.txt" > "$d/gfxinfo.txt"
  sed -e "s/TOTAL PSS: *[0-9]*/TOTAL PSS:    $5/" "$FIX/meminfo-36mb.txt" > "$d/meminfo.txt"
  echo "$d"
}
# Budget (ADR-0004): late <= 10%, p50 < 10 ms, p90 < 16.7 ms, PSS <= 120 MB.
check "exactly at every limit is within budget" 0 "WITHIN BUDGET" -- "$(edited at-limit 10.00 9 16 122880)"
check "late frames just over 10% is over budget" 1 "late frames 10.01% > 10%" -- "$(edited late 10.01 9 16 122880)"
check "p50 of 10 ms is over budget" 1 "p50 10 ms >= 10 ms" -- "$(edited p50 10.00 10 16 122880)"
check "p90 of 17 ms is over budget" 1 "p90 17 ms >= 16.7 ms" -- "$(edited p90 10.00 9 17 122880)"
check "PSS a KB over 120 MB is over budget" 1 "PSS 120.0 MB > 120 MB" -- "$(edited pss 10.00 9 16 122881)"

d="$(run_dir pss-peak gfxinfo-smooth.txt meminfo-36mb.txt)"
sed 's/TOTAL PSS: *[0-9]*/TOTAL PSS:    130048/' "$FIX/meminfo-36mb.txt" >> "$d/meminfo.txt"
cat "$FIX/meminfo-36mb.txt" >> "$d/meminfo.txt"
check "PSS is the peak of the samples taken during the run" 1 "PSS max 127.0 MB" "PSS 127.0 MB > 120 MB" -- "$d"

d="$(run_dir few gfxinfo-smooth.txt meminfo-36mb.txt)"
sed 's/^Total frames rendered: .*/Total frames rendered: 12/' "$FIX/gfxinfo-smooth.txt" > "$d/gfxinfo.txt"
check "a run that rendered almost nothing is invalid, not a pass" 3 "INVALID" "12 frames" -- "$d"
d="$WORK/empty"; mkdir -p "$d"; echo "No process found for: lab.shell" > "$d/gfxinfo.txt"; : > "$d/meminfo.txt"
check "a run with no frame stats is invalid" 3 "INVALID" "no frame stats" -- "$d"

# Several runs: late %, p50, p90, p99 are judged on their median across runs; PSS on the peak of all.
s1="$(run_dir m-s1 gfxinfo-smooth.txt meminfo-36mb.txt)"; s2="$(run_dir m-s2 gfxinfo-smooth.txt meminfo-36mb.txt)"
j1="$(run_dir m-j1 gfxinfo-janky.txt meminfo-36mb.txt)"; j2="$(run_dir m-j2 gfxinfo-janky.txt meminfo-36mb.txt)"
check "one janky run out of three does not fail the budget" 0 "run 1:" "run 2:" "run 3:" "median of 3 runs: late 4.42%, p50 8 ms, p90 14 ms, p99 48 ms" "WITHIN BUDGET" -- "$s1" "$j1" "$s2"
check "two janky runs out of three fail the budget" 1 "median of 3 runs: late 24.27%" "late frames 24.27% > 10%" -- "$j1" "$s1" "$j2"
check "PSS is the peak across all runs" 1 "PSS 127.0 MB > 120 MB" -- "$s1" "$WORK/pss-peak" "$s2"
check "an invalid run among valid ones makes the whole check invalid" 3 "INVALID" -- "$s1" "$WORK/few" "$s2"

echo "$passed passed, $failed failed"
[ $failed = 0 ]
