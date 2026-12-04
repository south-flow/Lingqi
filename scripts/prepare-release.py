"""Stage a local GitHub source snapshot and attach a separately built Android APK."""

import argparse
import hashlib
import re
import shutil
import subprocess
from pathlib import Path, PurePosixPath
from zipfile import ZIP_DEFLATED, ZipFile


ROOT = Path(__file__).resolve().parent.parent
SOURCE_DIRS = (
    "app/src/", "contracts/", "gradle/", "techroute_backend/", "sam2-main/sam2/", "examples/", "tests/", "agentarts/", "eval/", "deploy/",
)
SOURCE_FILES = {
    ".gitignore", "README.md", "LICENSE", "NOTICE", "Start-Backend.cmd", "build.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
    "settings.gradle.kts", "app/build.gradle.kts", "app/proguard-rules.pro", "sam2-main/LICENSE", "sam2-main/LICENSE_cctorch",
    "docs/release-review.md", "scripts/prepare-release.py",
    "docs/merge-review-2026-11-30.txt", "docs/topic2-review-2026-11-30.txt", "docs/agentarts-topic2-setup.txt",
    "docs/feature-audit-topic2-2026-12-02.txt", "scripts/verify_agentarts_live.py",
    "scripts/export_agent_tools.py", "scripts/eval_retrieval.py", "Start-Backend-WiFi.cmd",
    "scripts/export_knowledge.py", "scripts/eval_local_workflow.py", ".dockerignore",
    "scripts/eval_backend_answers.py",
    "docs/local-agent-implementation-2026-12-02.txt",
}
PRIVATE_SUFFIXES = {".apk", ".aab", ".jks", ".keystore", ".pt", ".pth", ".safetensors", ".ckpt", ".bin", ".pyc"}


def release_files() -> list[str]:
    listing = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"], cwd=ROOT,
    ).decode("utf-8")
    output = []
    for name in sorted(set(listing.split("\0"))):
        if name not in SOURCE_FILES and not name.startswith(SOURCE_DIRS):
            continue
        path = PurePosixPath(name)
        if path.suffix.lower() in PRIVATE_SUFFIXES or "__pycache__" in path.parts:
            continue
        if any(part.startswith(".env") for part in path.parts) and name != "techroute_backend/.env.example":
            continue
        source = ROOT / name
        if not source.is_file():
            continue
        if source.is_symlink() or not source.resolve().is_relative_to(ROOT):
            raise ValueError(f"Release file points outside the source tree: {name}")
        if source.stat().st_size > 100 * 1024**2:
            raise ValueError(f"Release source exceeds 100 MiB: {name}")
        output.append(name)
    return output


def sha256(path: Path) -> str:
    with path.open("rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True, help="new output directory")
    parser.add_argument("--apk", type=Path, required=True)
    args = parser.parse_args()
    version_text = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    version = re.search(r'\bversionName\s*=\s*"([0-9.]+)"', version_text).group(1)
    if not args.apk.is_file():
        parser.error(f"APK does not exist: {args.apk}")
    output = args.output.resolve()
    files = release_files()
    for required in ("README.md", "Start-Backend.cmd", "techroute_backend/.env.example", "examples/sample-manual.png"):
        if required not in files:
            parser.error(f"Missing required source file: {required}")
    output.mkdir(parents=True)
    source = output / "github-source"
    archive = output / f"lingqi-{version}-source.zip"
    with ZipFile(archive, "w", compression=ZIP_DEFLATED, compresslevel=6) as zipped:
        for name in files:
            target = source / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / name, target)
            zipped.write(target, arcname=f"lingqi-{version}/{name}")
    apk = output / f"lingqi-{version}-debug.apk"
    shutil.copyfile(args.apk, apk)
    (output / "SHA256SUMS.txt").write_text(
        "".join(f"{sha256(path)}  {path.name}\n" for path in (apk, archive)), encoding="utf-8",
    )
    print(f"Staged {len(files)} source files and the APK in {output}")


if __name__ == "__main__":
    main()
