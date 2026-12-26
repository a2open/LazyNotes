#!/bin/sh
set -eu

# SKIE 随 KMP 框架构建。Gradle 根据 Xcode 的目标平台与配置选择对应架构。
cd "$SRCROOT/../shared"
./gradlew :shared:embedAndSignAppleFrameworkForXcode
