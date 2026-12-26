#!/bin/bash
# 在 Xcode 已生成两端 Debug 产物后，将 Swift 桥接源码与 Kotlin 静态库组成独立的本地包。
set -eu
cd "$(dirname "$0")/../shared/build"
out="$PWD/LazyNotesShared"
tmp=$(mktemp -d "$PWD/package.XXXXXX")
trap 'rm -r "$tmp"' EXIT
if [[ -e "$out" ]]; then
    echo "请先移走旧产物 $out" >&2
    exit 1
fi
diff -qr SPMPackage/{iosArm64,iosSimulatorArm64}/Debug/Sources
cp -R SPMPackage/iosArm64/Debug/{Sources,Package.swift} "$tmp/"
# SwiftPM 负责编译并链接所有源目标，不再自动查找 Xcode 脚本合并后的同名库。
find "$tmp/Sources" -name module.modulemap -exec sed -i '' '/^ *link "/d' {} +
sed -i '' 's/^    products:/    platforms: [.iOS("18.0")], products:/
 /^    targets: \[$/a\
        .binaryTarget(name: "SwiftExportBinary", path: "SwiftExportBinary.xcframework"),
s/dependencies: \["ExportedKotlinPackages"/dependencies: ["SwiftExportBinary", "ExportedKotlinPackages"/' "$tmp/Package.swift"
grep -q 'dependencies: \["SwiftExportBinary"' "$tmp/Package.swift"
xcodebuild -create-xcframework \
    -library "$PWD/bin/iosArm64/SwiftExportBinaryDebugStatic/libSwiftExportBinary.a" \
    -library "$PWD/bin/iosSimulatorArm64/SwiftExportBinaryDebugStatic/libSwiftExportBinary.a" \
    -output "$tmp/SwiftExportBinary.xcframework"
mv "$tmp" "$out"
trap - EXIT
