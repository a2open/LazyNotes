"""在同一临时 Maven 仓库验证 SDK 快照隔离和发布顺序。"""
import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

SHARED = Path(__file__).resolve().parents[1]
WRAPPER = SHARED / ("gradlew.bat" if os.name == "nt" else "gradlew")
CATALOG = SHARED.parent / "gradle/lazynotes.versions.toml"
ROOT_TASK = ":shared:publishKotlinMultiplatformPublicationToLocalSdkRepository"
ANDROID_TASK = ":shared:publishAndroidPublicationToLocalSdkRepository"


class SdkCatalogTest(unittest.TestCase):
    def test_versioned_delivery(self):
        with tempfile.TemporaryDirectory() as directory:
            repo = Path(directory)
            source = repo / "candidate.toml"
            modules = repo / "com/lazynotes"
            original = CATALOG.read_text(encoding="utf-8")

            def publish(version, task, *, capture_output=False):
                text = re.sub(r'(?m)^sharedSdk = ".*"$', f'sharedSdk = "{version}"', original)
                source.write_text(text, encoding="utf-8")
                subprocess.run(
                    [str(WRAPPER), "--quiet", f"-PsharedRepo={repo}", f"-PversionCatalog={source}", task],
                    cwd=SHARED, check=True, capture_output=capture_output,
                )

            # 仅根元数据可用时，客户端还不能切换到新版本。
            publish("0.3.0", ANDROID_TASK)
            first = repo / "catalog/0.3.0" / CATALOG.name
            first_content = source.read_bytes()
            self.assertEqual(first.read_bytes(), first_content)
            publish("0.3.1", ROOT_TASK)
            second = repo / "catalog/0.3.1" / CATALOG.name
            self.assertFalse(second.exists())

            # 后续发布不覆盖旧快照，单独调用 Android 任务也必须补齐根元数据。
            publish("0.3.1", ANDROID_TASK)
            self.assertEqual(second.read_bytes(), source.read_bytes())
            self.assertEqual(first.read_bytes(), first_content)
            self.assertFalse((repo / "catalog" / CATALOG.name).exists())
            for version in ("0.3.0", "0.3.1"):
                self.assertTrue((modules / f"shared/{version}/shared-{version}.module").is_file())
                self.assertTrue((modules / f"shared-android/{version}/shared-android-{version}.aar").is_file())

            # 用普通文件占用 AAR 的版本目录，模拟根元数据成功后 Android 发布失败。
            (modules / "shared-android/0.3.2").touch()
            with self.assertRaises(subprocess.CalledProcessError) as failure:
                publish("0.3.2", ANDROID_TASK, capture_output=True)
            self.assertIn(ANDROID_TASK.encode(), failure.exception.stderr + failure.exception.stdout)
            self.assertTrue((modules / "shared/0.3.2/shared-0.3.2.module").is_file())
            self.assertFalse((repo / "catalog/0.3.2" / CATALOG.name).exists())
            self.assertEqual(first.read_bytes(), first_content)


if __name__ == "__main__":
    unittest.main()
