# iOS 客户端

Xcode 工程为 LazyNotes.xcodeproj，最低 iOS 15.0，SwiftUI 原生入口直接调用 `TimelinePreview.shared.snapshot()`。本阶段只展示 KMP 传入的标题、样例 ID 和正文。后续引入可变状态时再接入 ObservableObject。

## 源码联调

打开工程选择 LazyNotes scheme 和 arm64 模拟器。Xcode 在编译 Swift 前执行 [build-shared.sh](build-shared.sh)，进入 ../shared 并调用 `:shared:embedAndSignAppleFrameworkForXcode`。脚本默认使用 Gradle Wrapper，需能找到 JDK 17、Android SDK 和完整 Xcode。真机运行需配置自己的签名团队。

在 iosApp 目录下验证模拟器构建：

```sh
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

## 仅验证原生链接

当 Gradle 无法启动时，以下可选命令使用本机 Kotlin/Native 编译相同的 commonMain 源码。只适用于第一阶段无外部依赖的快照，不能验证 Gradle 接线、Room 或 KSP。需将 kotlinc-native 加入 PATH。

```sh
set -eu
out=$(mktemp -d)
for sdk in iphonesimulator iphoneos; do
  target=ios_simulator_arm64
  if [ "$sdk" = iphoneos ]; then target=ios_arm64; fi
  mkdir -p "$out/$sdk"
  kotlinc-native ../shared/shared/src/commonMain/kotlin/com/lazynotes/shared/*.kt \
    -target "$target" -produce framework -Xstatic-framework \
    -Xbinary=bundleId=com.lazynotes.shared -o "$out/$sdk/LazyNotesShared"
  xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
    -sdk "$sdk" -arch arm64 -derivedDataPath "$out/DerivedData" \
    CODE_SIGNING_ALLOWED=NO USE_PREBUILT_KMP=YES KMP_FRAMEWORK_DIR="$out/$sdk" build
done
```

上述覆盖项只在单次命令中生效。不要将模拟器和真机 Framework 混用。
