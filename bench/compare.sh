#!/bin/zsh
# Same-work speed comparison of Plasma and Timefold (see docs/benchmarks.md, "Same work, both
# sides"). Both solvers run the default phases with a local search step limit, so they make the
# same moves and end on the same score; only the time differs.
#
#   bench/compare.sh [rounds]      (default 5; prints a raw log to stdout)
#
# Needs bench/java built: cd bench/java && mvn -q package && mvn -q dependency:build-classpath -Dmdep.outputFile=cp.txt
set -e
cd "$(dirname "$0")/.."
export PATH=$HOME/.blood/bin:$PATH
ROUNDS=${1:-5}
JAVA_CP="target/classes:$(cat bench/java/cp.txt)"

tf() { # <reps> <class> <args...>: Timefold phase lines (CH and LS: elapsed ms, moves/s) and score
  local reps=$1; shift
  (cd bench/java && java -Dreps=$reps -Dorg.slf4j.simpleLogger.defaultLogLevel=info -cp "$JAVA_CP" bench.$1 "${@:2}" 2>&1) \
    | grep -E "phase \([0-9]\) ended|^score" | tail -3 \
    | sed -E 's/.*(Construction Heuristic|Local Search) phase \([0-9]\) ended: time spent \(([0-9]+)\).*move evaluation speed \(([0-9]+)\/sec\).*/\1 \2 \3/' \
    | sed -E 's/Construction Heuristic/CH/; s/Local Search/LS/' | tr '\n' ' '
}
pl() { # <entry> <args...>: Plasma score and totals
  blood run --release "$1" -- "${@:2}" 2>&1 | grep -E "^score|^spent" | tr '\n' ' '
}

echo "# $(date '+%Y-%m-%d %H:%M'), $(sysctl -n machdep.cpu.brand_string), $(java -version 2>&1 | head -1), $(blood --version 2>&1 | head -1)"
echo "# load before: $(uptime | sed 's/.*load averages: //')"
run() { # <label> <java class> <blood entry> <ch args...> -- <ls args...>
  local label=$1 j=$2 b=$3; shift 3
  local ch=() ls=()
  while [[ $1 != -- ]]; do ch+=$1; shift; done; shift; ls=("$@")
  echo "## $label"
  for r in $(seq 1 $ROUNDS); do echo "warm $r | TF $(tf 2 $j "${ls[@]}") | PL $(pl $b "${ls[@]}")"; done
  for r in 1 2; do echo "cold $r | TF $(tf 1 $j "${ls[@]}")"; done
  for r in 1 2 3; do echo "plasma ch $r | $(pl $b "${ch[@]}")"; done
}
run school SchoolBench plasma.bench.main 600 - - ch -- 600 - - ls 100000
run employees EmployeeBench plasma.bench.employees.main 600 - 1 ch:DEFAULT 30 14 -- 600 - 1 ls 30 14 50000
run routing VrpBench plasma.bench.vrp.main 600 - 1 ch 8 120 -- 600 - 1 ls 8 120 30000
echo "# load after: $(uptime | sed 's/.*load averages: //')"
