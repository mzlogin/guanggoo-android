#!/usr/bin/env python3
"""guanggoo-android 发版辅助脚本。

子命令：
  info                收集版本信息、上一个标签、该标签之后的提交列表（JSON）。
  build               编译 release APK，复制到仓库外的暂存目录并计算 md5（JSON）。
  validate-changelog  校验并规范化变更日志，保证按 新增/修复/优化 排序（JSON）。
  update-gh-pages     在 gh-pages 分支覆盖 APK、更新 README.md 与 update.json。

约定：仓库根目录默认由脚本所在位置推导，也可用 --repo 或环境变量
GUANGGOO_REPO 覆盖。所有修改类操作只改文件，不提交、不推送。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

PREFIXES = ("新增", "修复", "优化")
RANK = {prefix: index for index, prefix in enumerate(PREFIXES)}
APK_ASSET_NAME = "guozaoke-release-latest.apk"
RELEASE_NOTES_MARKER = "## 版本说明"
# 固定暂存目录：不能用 tempfile.gettempdir()，macOS 上它会解析成 $TMPDIR
# (/var/folders/.../T)，与 SKILL.md 里写的 /tmp/guanggoo-release 不一致。
DEFAULT_STAGING_DIR = "/tmp/guanggoo-release"


# --------------------------------------------------------------------------- #
# 基础工具
# --------------------------------------------------------------------------- #

def resolve_repo(override: str | None) -> Path:
    if override:
        return Path(override).expanduser().resolve()
    env = os.environ.get("GUANGGOO_REPO")
    if env:
        return Path(env).expanduser().resolve()
    # 脚本原位：<repo>/.workbuddy/skills/guanggoo-android-release/scripts/release.py
    # 注意：脚本被复制到 /tmp/... 后层数不足，parents[4] 会抛 IndexError，需先判断
    path = Path(__file__).resolve()
    if len(path.parents) > 4:
        in_place = path.parents[4]
        if (in_place / ".git").exists():
            return in_place
    # 脚本被复制到暂存目录后在 gh-pages 上运行：从 cwd 反推仓库根目录
    cwd = Path.cwd().resolve()
    result = subprocess.run(
        ["git", "rev-parse", "--show-toplevel"], cwd=cwd, capture_output=True, text=True
    )
    if result.returncode == 0 and result.stdout.strip():
        return Path(result.stdout.strip())
    raise RuntimeError("无法确定仓库根目录，请用 --repo 显式指定")


def git(repo: Path, *args: str, check: bool = True) -> str:
    result = subprocess.run(
        ["git", *args],
        cwd=repo,
        capture_output=True,
        text=True,
    )
    if check and result.returncode != 0:
        raise RuntimeError(
            f"git {' '.join(args)} 失败 ({result.returncode}):\n{result.stderr.strip()}"
        )
    return result.stdout.strip()


def md5_of(path: Path) -> str:
    digest = hashlib.md5()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_changelog(path_text: str) -> list[str]:
    """读取变更日志，每行一项，去掉可选的 '1. ' 序号。"""
    if path_text == "-":
        raw = sys.stdin.read()
    else:
        raw = Path(path_text).expanduser().read_text(encoding="utf-8")
    items: list[str] = []
    for line in raw.splitlines():
        line = line.strip()
        if not line:
            continue
        line = re.sub(r"^\d+[.、)]\s*", "", line)
        items.append(line)
    return items


def numbered(items: list[str]) -> str:
    return "\n".join(f"{index}. {item}" for index, item in enumerate(items, 1))


def validate_items(items: list[str]) -> list[str]:
    """返回错误列表；空列表表示合法。"""
    errors: list[str] = []
    if not items:
        return ["变更日志为空"]
    last_rank = -1
    for index, item in enumerate(items, 1):
        prefix = next((p for p in PREFIXES if item.startswith(p)), None)
        if prefix is None:
            errors.append(f"第 {index} 项未以 新增/修复/优化 开头: {item}")
            continue
        rank = RANK[prefix]
        if rank < last_rank:
            errors.append(f"第 {index} 项顺序错误（{prefix} 排在更靠后的类型之后）: {item}")
        last_rank = max(last_rank, rank)
    return errors


def current_version(repo: Path) -> tuple[int, str, str]:
    version_code = int(git(repo, "rev-list", "HEAD", "--count"))
    props_text = (repo / "config" / "version.properties").read_text(encoding="utf-8")
    major = None
    for line in props_text.splitlines():
        if line.startswith("MAJOR_VERSION_NAME="):
            major = line.split("=", 1)[1].strip()
    if not major:
        raise RuntimeError("config/version.properties 缺少 MAJOR_VERSION_NAME")
    version_name = f"{major}.{version_code}"
    return version_code, version_name, f"v{version_name}"


def emit(payload: dict) -> None:
    print(json.dumps(payload, ensure_ascii=False, indent=2))


def require_success(result: subprocess.CompletedProcess, what: str) -> None:
    if result.returncode != 0:
        raise RuntimeError(f"{what} 失败 ({result.returncode})")


# --------------------------------------------------------------------------- #
# 子命令
# --------------------------------------------------------------------------- #

def cmd_info(args: argparse.Namespace) -> None:
    repo = resolve_repo(args.repo)
    branch = git(repo, "branch", "--show-current")
    dirty = git(repo, "status", "--porcelain")
    version_code, version_name, tag = current_version(repo)
    tag_exists = bool(git(repo, "rev-parse", "-q", "--verify", f"refs/tags/{tag}", check=False))
    previous_tag = git(repo, "describe", "--tags", "--abbrev=0", "HEAD", check=False)
    commits: list[str] = []
    if previous_tag:
        output = git(
            repo,
            "log",
            "--no-merges",
            "--pretty=format:%h %s",
            f"{previous_tag}..HEAD",
        )
        commits = [line for line in output.splitlines() if line.strip()]
    ahead_behind = git(
        repo, "rev-list", "--left-right", "--count", "HEAD...origin/master", check=False
    )
    gh_ok = subprocess.run(
        ["gh", "auth", "status"], capture_output=True, text=True
    ).returncode == 0
    emit(
        {
            "repo": str(repo),
            "branch": branch,
            "clean": not dirty,
            "dirty_files": dirty.splitlines(),
            "version_code": version_code,
            "major_version_name": version_name.rsplit(".", 1)[0],
            "version_name": version_name,
            "tag": tag,
            "tag_exists": tag_exists,
            "previous_tag": previous_tag or None,
            "commits_since_previous": commits,
            "commit_count": len(commits),
            "ahead_behind_HEAD_origin_master": ahead_behind or None,
            "gh_authenticated": gh_ok,
            "expected_apk_name": f"guanggoo_github_v{version_name}_release.apk",
        }
    )


def cmd_build(args: argparse.Namespace) -> None:
    repo = resolve_repo(args.repo)
    version_code, version_name, tag = current_version(repo)

    print(f"正在编译 release APK（{version_name}）...", file=sys.stderr)
    require_success(
        subprocess.run(["./gradlew", "assembleGithubRelease"], cwd=repo),
        "gradlew assembleGithubRelease",
    )

    apk_dir = repo / "app" / "build" / "outputs" / "apk" / "github" / "release"
    expected_name = f"guanggoo_github_v{version_name}_release.apk"
    apk = apk_dir / expected_name
    if not apk.is_file():
        found = sorted(p.name for p in apk_dir.glob("*.apk")) if apk_dir.is_dir() else []
        raise RuntimeError(
            f"未找到预期 APK: {apk}\n目录中现有 APK: {found}\n"
            "请检查编译是否成功、version.properties 是否正确。"
        )

    staging = Path(args.staging_dir).expanduser().resolve()
    staging.mkdir(parents=True, exist_ok=True)
    staged_apk = staging / APK_ASSET_NAME
    shutil.copy2(apk, staged_apk)

    emit(
        {
            "apk_source": str(apk),
            "apk_staged": str(staged_apk),
            "version_code": version_code,
            "version_name": version_name,
            "tag": tag,
            "md5": md5_of(staged_apk),
            "size_bytes": staged_apk.stat().st_size,
        }
    )


def cmd_validate_changelog(args: argparse.Namespace) -> None:
    items = read_changelog(args.file)
    errors = validate_items(items)
    if errors:
        raise RuntimeError("变更日志校验失败:\n  - " + "\n  - ".join(errors))
    emit({"items": items, "text": numbered(items), "count": len(items)})


def cmd_update_gh_pages(args: argparse.Namespace) -> None:
    repo = resolve_repo(args.repo)
    branch = git(repo, "branch", "--show-current")
    if branch != "gh-pages":
        raise RuntimeError(f"当前分支是 {branch}，请先切换到 gh-pages 再执行本命令")

    apk = Path(args.apk).expanduser().resolve()
    if not apk.is_file():
        raise RuntimeError(f"APK 不存在: {apk}")

    items = read_changelog(args.changelog_file)
    errors = validate_items(items)
    if errors:
        raise RuntimeError("变更日志校验失败:\n  - " + "\n  - ".join(errors))

    version_name = args.version_name
    tag = f"v{version_name}"
    version_code = int(args.version_code)
    changelog_text = numbered(items)

    readme = repo / "README.md"
    update_json = repo / "update.json"
    if not readme.is_file() or not update_json.is_file():
        raise RuntimeError("gh-pages 分支缺少 README.md 或 update.json")
    readme_text = readme.read_text(encoding="utf-8")
    if RELEASE_NOTES_MARKER not in readme_text:
        raise RuntimeError(f"README.md 中未找到 '{RELEASE_NOTES_MARKER}'")
    if re.search(rf"(?m)^###\s+{re.escape(tag)}\s*$", readme_text):
        raise RuntimeError(f"README.md 已存在 {tag} 版本说明，未做任何修改（避免重复插入）")
    try:
        data = json.loads(update_json.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise RuntimeError(f"update.json 不是合法 JSON: {exc}") from exc

    if not args.download_url.startswith("https://gh-proxy.org/"):
        raise RuntimeError(
            "downloadUrl 必须以 https://gh-proxy.org/ 开头，实际为: " + args.download_url
        )

    # 校验全部通过后再落盘
    target_apk = repo / APK_ASSET_NAME
    shutil.copy2(apk, target_apk)

    marker_index = readme_text.index(RELEASE_NOTES_MARKER)
    line_end = readme_text.index("\n", marker_index)
    insert_at = line_end + 1
    while insert_at < len(readme_text) and readme_text[insert_at] == "\n":
        insert_at += 1
    section = f"### {tag}\n\n{changelog_text}\n\n"
    readme.write_text(
        readme_text[:insert_at] + section + readme_text[insert_at:],
        encoding="utf-8",
    )

    data["versionCode"] = version_code
    data["versionName"] = version_name
    data["downloadUrl"] = args.download_url
    data["changeLog"] = changelog_text
    data["md5"] = md5_of(target_apk)
    if args.force_update is not None:
        data["forceUpdate"] = args.force_update.lower() in ("true", "1", "yes")
    update_json.write_text(
        json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )

    emit(
        {
            "branch": branch,
            "version_name": version_name,
            "tag": tag,
            "updated_files": [APK_ASSET_NAME, "README.md", "update.json"],
            "md5": data["md5"],
            "download_url": data["downloadUrl"],
            "change_log": changelog_text,
        }
    )


# --------------------------------------------------------------------------- #
# 入口
# --------------------------------------------------------------------------- #

def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", help="仓库根目录，默认由脚本位置推导")
    sub = parser.add_subparsers(dest="command", required=True)

    info = sub.add_parser("info", help="输出版本、上一个标签与提交列表（JSON）")
    info.set_defaults(func=cmd_info)

    build = sub.add_parser("build", help="编译并暂存 release APK")
    build.add_argument(
        "--staging-dir",
        default=DEFAULT_STAGING_DIR,
        help=f"APK 暂存目录（默认 {DEFAULT_STAGING_DIR}）",
    )
    build.set_defaults(func=cmd_build)

    validate = sub.add_parser("validate-changelog", help="校验变更日志格式与排序")
    validate.add_argument("--file", required=True, help="变更日志文件，'-' 表示标准输入")
    validate.set_defaults(func=cmd_validate_changelog)

    update = sub.add_parser("update-gh-pages", help="更新 gh-pages 上的 APK 与版本信息")
    update.add_argument("--version-name", required=True, help="版本名，如 2.4.200")
    update.add_argument("--version-code", required=True, help="版本号（git 提交数）")
    update.add_argument("--changelog-file", required=True, help="每行一条的变更日志文件")
    update.add_argument("--apk", required=True, help="暂存的 APK 路径")
    update.add_argument("--download-url", required=True, help="gh-proxy 代理后的下载地址")
    update.add_argument("--force-update", help="可选，覆盖 update.json 的 forceUpdate")
    update.set_defaults(func=cmd_update_gh_pages)

    return parser


def main() -> None:
    args = build_parser().parse_args()
    try:
        args.func(args)
    except RuntimeError as exc:
        print(f"错误: {exc}", file=sys.stderr)
        raise SystemExit(1) from exc


if __name__ == "__main__":
    main()
