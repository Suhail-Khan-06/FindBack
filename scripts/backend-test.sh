#!/usr/bin/env bash
# Runs backend tests and prints a compact summary (compile errors, failures, per-class counts).
cd "$(dirname "$0")/../backend" || exit 1
./mvnw -B "$@" test > target-test.log 2>&1
status=$?
grep -E "COMPILATION ERROR|\.java:\[[0-9]+|Tests run:.*Fail|<<< FAIL|expected|Caused by" target-test.log | grep -v "^\[INFO\]" | head -60
grep -E "Tests run: [0-9]+, Failures" target-test.log | tail -1
rm -f target-test.log
exit $status
