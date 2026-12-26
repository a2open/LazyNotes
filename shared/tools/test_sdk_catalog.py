"""在同一临时 Maven 仓库验证 SDK 快照隔离和发布顺序。"""
import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

SHARED = Path(__file__).resolve().parents[1]
WRAPPER = SHARED / ("gradlew.bat" if os.name == "nt" else "gradlew")
CATALOG = SHARED.parent / "gradle/sdk.versions.toml"
ROOT_TASK = ":shared:publishKotlinMultiplatformPublicationToLocalSdkRepository"
ANDROID_TASK = ":shared:publishAndroidPublicationToLocalSdkRepository"


def run_publish(repo, source, task, *, capture_output=False):
    subprocess.run(
        [str(WRAPPER), "--quiet", f"-PsharedRepo={repo}", f"-PversionCatalog={source}", task],
        cwd=SHARED, check=True, capture_output=capture_output,
    )


class SdkCatalogTest(unittest.TestCase):
    def test_reject_invalid_contract(self):
        # 旧版应用依赖或错误的 Maven 坐标都不能随 SDK 交付。
        original = CATALOG.read_text(encoding="utf-8")
        invalid = {
            "private_plugin": original + '\n[plugins]\nandroid-application = { id = "com.android.application", version = "9.3.1" }\n',
            "wrong_module": original.replace("com.lazynotes:shared", "com.lazynotes:other"),
        }
        for case, text in invalid.items():
            with self.subTest(case=case), tempfile.TemporaryDirectory() as directory:
                repo = Path(directory)
                source = repo / "candidate.toml"
                source.write_text(text, encoding="utf-8")
                with self.assertRaises(subprocess.CalledProcessError) as failure:
                    run_publish(repo, source, ANDROID_TASK, capture_output=True)
                self.assertIn(b"-PversionCatalog", failure.exception.stderr + failure.exception.stdout)
                self.assertFalse((repo / "catalog").exists())
                self.assertFalse((repo / "com").exists())

    def test_versioned_delivery(self):
        with tempfile.TemporaryDirectory() as directory:
            repo = Path(directory)
            source = repo / "candidate.toml"
            modules = repo / "com/lazynotes"
            original = CATALOG.read_text(encoding="utf-8")

            def publish(version, task, *, capture_output=False):
                text = re.sub(r'(?m)^sharedSdk = ".*"$', f'sharedSdk = "{version}"', original)
                source.write_text(text, encoding="utf-8")
                run_publish(repo, source, task, capture_output=capture_output)

            # 同版本重新发布只写新文件，原有客户端仍能读取旧快照。
            legacy = repo / "catalog/0.3.0/lazynotes.versions.toml"
            legacy.parent.mkdir(parents=True)
            legacy.write_bytes(b"# legacy catalog\n")
            publish("0.3.0", ANDROID_TASK)
            first = repo / "catalog/0.3.0" / CATALOG.name
            first_content = source.read_bytes()
            self.assertEqual(first.read_bytes(), first_content)
            self.assertEqual(legacy.read_bytes(), b"# legacy catalog\n")

            # 仅根元数据可用时，客户端还不能切换到新版本。
            publish("0.3.1", ROOT_TASK)
            second = repo / "catalog/0.3.1" / CATALOG.name
            self.assertFalse(second.exists())

            # 后续发布不覆盖旧快照，单独调用 Android 任务也必须补齐根元数据。
            publish("0.3.1", ANDROID_TASK)
            self.assertEqual(second.read_bytes(), source.read_bytes())
            self.assertEqual(list(second.parent.iterdir()), [second])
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
