#!/bin/sh
set -e
cd "$(dirname "$0")/.."
out=$(mktemp -d)
javac -encoding utf-8 -d "$out" app/src/main/java/it/approdo/tv/Urls.java \
    app/src/main/java/it/approdo/tv/Transfer.java \
    app/src/main/java/it/approdo/tv/FileOps.java tests/CoreTest.java
java -Dhttp.proxyHost= -cp "$out" CoreTest
rm -rf "$out"
