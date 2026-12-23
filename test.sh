#!/bin/bash
# Desktop tests for the logic that does not depend on Android.
set -e
cd "$(dirname "$0")"
[ -n "$JAVA_HOME" ] && export PATH="$JAVA_HOME/bin:$PATH"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" src/com/notificationforwarder/Core.java test/CoreTest.java
java -cp "$out" CoreTest
