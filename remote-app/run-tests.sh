#!/bin/bash
# Checks the app's connection code against a pretend TV on this computer (about 20 seconds). No real TV or phone needed.
# Needs a JDK (17 or newer): set JAVA_HOME, or have java and javac on the PATH.
cd "$(dirname "$0")" || exit 1; J="${JAVA_HOME:+$JAVA_HOME/bin/}"; mkdir -p build/jvm build/tmp
"${J}javac" -Xlint:all,-try,-serial -encoding UTF-8 -d build/jvm app/src/main/java/com/tvglowup/remote/{Wire,Identity,Pairing,TvLink}.java test/com/tvglowup/remote/*.java || exit 1
for part in main silent pings; do   # three independent parts, side by side
  timeout 50 "${J}java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Djava.io.tmpdir=build/tmp -cp build/jvm com.tvglowup.remote.LinkTest $part > build/test-$part.txt 2>&1 & pids="$pids $!"
done
bad=0; for p in $pids; do wait $p || bad=1; done
cat build/test-*.txt; [ $bad = 0 ] && echo ALL PASSED; exit $bad
