#!/bin/zsh
# Memory comparison of Plasma and Timefold on the same step-limited searches as compare.sh.
# Peak resident set size (macOS `/usr/bin/time -l`) per run; for Timefold also a max-heap sweep
# with GC count, total GC pause time and the largest heap occupancy after a collection.
#
#   bench/memory.sh > bench/reports/$(date +%F)-memory.log
set -e
cd "$(dirname "$0")/.."
export PATH=$HOME/.blood/bin:$PATH
BIN=$(mktemp -d)
GC=$BIN/gc.txt
JAVA_CP="target/classes:$(cat bench/java/cp.txt)"
mb() { awk '/maximum resident/ {printf "%.1f MB", $1 / 1048576}'; }

echo "# $(date '+%Y-%m-%d %H:%M'), $(sysctl -n machdep.cpu.brand_string), $(( $(sysctl -n hw.memsize) / 1073741824 )) GB RAM, $(java -version 2>&1 | head -1), $(blood --version 2>&1 | head -1)"
echo "# load before: $(uptime | sed 's/.*load averages: //')"
blood build plasma.bench.main --release -o $BIN/school > /dev/null
blood build plasma.bench.employees.main --release -o $BIN/employees > /dev/null
blood build plasma.bench.vrp.main --release -o $BIN/vrp > /dev/null
echo "# plasma binaries: $(ls -l $BIN/school $BIN/employees $BIN/vrp | awk '{printf "%s %d KB  ", $9, $5 / 1024}' | sed "s|$BIN/||g")"
echo "# timefold classpath: $(tr ':' '\n' < bench/java/cp.txt | xargs du -ck | tail -1 | awk '{printf "%d KB", $1}') of jars, plus the JDK"

run() { # <label> <binary> <java class> <args...>
  local label=$1 b=$2 j=$3; shift 3
  echo "## $label"
  echo "plasma: $(/usr/bin/time -l $BIN/$b "$@" 2>&1 | tee $GC | grep '^score' | cut -c7-) | RSS $(mb < $GC)"
  for x in 16m 32m 64m 128m default; do
    local opt=(); [[ $x != default ]] && opt=(-Xmx$x)
    (cd bench/java && /usr/bin/time -l java $opt -Xlog:gc:stdout -cp "$JAVA_CP" bench.$j "$@" > $GC 2>&1) || true
    echo "timefold Xmx $x: $(grep '^score' $GC | cut -c7-) | RSS $(mb < $GC) | GCs $(grep -c Pause $GC) | pauses $(grep Pause $GC | grep -oE '[0-9.]+ms$' | tr -d 'ms' | awk '{s += $1} END {printf "%.0f", s}') ms | max after GC $(grep -oE '[0-9]+M->[0-9]+M' $GC | sed -E 's/.*->//; s/M//' | sort -n | tail -1) MB"
  done
}
run school school SchoolBench 600 - - ls 100000
run employees employees EmployeeBench 600 - 1 ls 30 14 50000
run routing vrp VrpBench 600 - 1 ls 8 120 30000

echo "## baselines"
echo "java -version: $(/usr/bin/time -l java -Xmx64m -version 2>&1 | mb)"
echo "timefold loaded, scoring one solution (school): $( (cd bench/java && /usr/bin/time -l java -Xmx64m -cp "$JAVA_CP" bench.SchoolBench 0 score < /dev/null 2>&1 >/dev/null) | mb)"
echo "plasma school 10000 steps: $(/usr/bin/time -l $BIN/school 600 - - ls 10000 2>&1 >/dev/null | mb)"
echo "plasma routing 3000 steps: $(/usr/bin/time -l $BIN/vrp 600 - 1 ls 8 120 3000 2>&1 >/dev/null | mb)"
echo "# load after: $(uptime | sed 's/.*load averages: //')"
rm -rf $BIN
