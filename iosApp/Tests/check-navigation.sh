#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
workdir=$(mktemp -d)
trap 'rm -rf "$workdir"' EXIT
xcrun swiftc -swift-version 6 \
    LazyNotes/Navigation/AppDestination.swift \
    LazyNotes/Navigation/AppNavigator.swift \
    LazyNotes/Features/Search/SelectedNoteResult.swift \
    Tests/AppNavigatorTests.swift -o "$workdir/AppNavigatorTests"
"$workdir/AppNavigatorTests"
