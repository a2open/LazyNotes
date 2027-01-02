#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
./Tests/check-navigation.sh
workdir=$(mktemp -d)
trap 'rm -rf "$workdir"' EXIT
xcrun swiftc -swift-version 6 \
    LazyNotes/Core/UI/Format/NoteTimeFormatter.swift \
    Tests/NoteTimeFormatterTests.swift -o "$workdir/NoteTimeFormatterTests"
"$workdir/NoteTimeFormatterTests"
