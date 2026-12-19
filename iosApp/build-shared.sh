#!/bin/sh
set -eu

# Swift Export 直接输出到 Xcode 的 BUILT_PRODUCTS_DIR，由 Swift 自动链接。
cd "$SRCROOT/../shared"
./gradlew :shared:embedSwiftExportForXcode
