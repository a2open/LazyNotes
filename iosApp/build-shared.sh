#!/bin/sh
set -eu

# 可选的离线验证模式：使用同一源码预编译的静态 Framework。
if [ "${USE_PREBUILT_KMP:-NO}" = YES ]; then
    test -f "$KMP_FRAMEWORK_DIR/LazyNotesShared.framework/LazyNotesShared" || {
        echo "error: LazyNotesShared.framework missing in $KMP_FRAMEWORK_DIR"
        exit 1
    }
    exit 0
fi

cd "$SRCROOT/../shared"
./gradlew :shared:embedAndSignAppleFrameworkForXcode
