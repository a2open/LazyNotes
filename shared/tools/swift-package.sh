#!/bin/bash
# 使用同一份源码生成两个 arm64 静态框架，避免混用旧的 Swift Export 产物。
set -eu
cd "$(dirname "$0")/.."
build="$PWD/shared/build"
out="$build/LazyNotesShared"
if [[ -e "$out" ]]; then
    echo "请先移走旧产物 $out" >&2
    exit 1
fi

./gradlew -PdistributeFramework=true :shared:linkDebugFrameworkIosArm64 :shared:linkDebugFrameworkIosSimulatorArm64
tmp=$(mktemp -d "$build/package.XXXXXX")
trap 'rm -r "$tmp"' EXIT
xcodebuild -create-xcframework \
    -framework "$build/bin/iosArm64/debugFramework/LazyNotesShared.framework" \
    -framework "$build/bin/iosSimulatorArm64/debugFramework/LazyNotesShared.framework" \
    -output "$tmp/LazyNotesShared.xcframework"
cat > "$tmp/Package.swift" <<'SWIFT'
// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "LazyNotesShared",
    platforms: [.iOS(.v18)],
    products: [
        .library(name: "LazyNotesSharedLibrary", targets: ["LazyNotesShared"])
    ],
    targets: [
        .binaryTarget(name: "LazyNotesShared", path: "LazyNotesShared.xcframework")
    ]
)
SWIFT
mv "$tmp" "$out"
trap - EXIT
