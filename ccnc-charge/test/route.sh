#!/bin/bash
set -eu
cd "$(dirname "$0")"/../..
out=$(mktemp -d)
trap 'rm -f "$out"/*.class "$out"/dev/ccnc/common/*.class; rmdir "$out"/dev/ccnc/common "$out"/dev/ccnc "$out"/dev "$out"' EXIT
javac -d "$out" ccnc-common/java/dev/ccnc/common/RoutePlan.java ccnc-charge/test/RoutePlanTest.java
java -cp "$out" RoutePlanTest "$@"
