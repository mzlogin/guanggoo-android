---
name: guanggoo-android-release
description: 为 guanggoo-android 项目执行完整发版流程：release 编译 APK、给 master 分支打 v2.x.x 标签、创建 GitHub Release（变更日志按 新增/修复/优化 分类排序）、切换到 gh-pages 分支覆盖最新 APK 并更新 README.md 版本说明与 update.json（downloadUrl 使用 https://gh-proxy.org/ 代理 GitHub Release 下载地址）。当用户要求打包、发版、发布新版本、打标签、创建 Release、更新下载站或更新 gh-pages 时，应使用本 skill。
agent_created: true
---

# guanggoo-android 发版打包

## Overview

guanggoo-android 的发版涉及四个互相衔接的环节：编译签名 APK、给 master 打版本标签、发布 GitHub Release、把产物同步到 gh-pages 下载站。版本号由 `config/version.properties` 的 `MAJOR_VERSION_NAME` 加上 `git rev-list HEAD --count` 自动推导，无需手工编造。本 skill 把这条链路固化成可重复执行的流程，并用 `scripts/release.py` 承接确定性的文件操作。

## 何时使用

- 用户说“打包”“发版”“发布新版本”“打个 tag”“创建 Release”“更新下载站/更新 gh-pages”。
- 用户给出一批提交，要求按 新增 / 修复 / 优化 整理成 Release 变更日志。
- 需要把最新 release APK 同步到 `https://mazhuang.org/guanggoo-android/` 下载页。

## 关键约定（先读，避免踩坑）

1. **版本号自动推导，不要手写。** `versionCode = git rev-list HEAD --count`，`versionName = MAJOR_VERSION_NAME + "." + versionCode`，标签为 `v{versionName}`。当前示例：`2.4.200` / `v2.4.200`。
2. **只能在 master 上打标签，且工作区必须干净、与 origin/master 同步。** 若 `info` 显示 `clean: false` 或 `ahead_behind_HEAD_origin_master` 不是 `0\t0`，先让用户处理，不要继续。
3. **外部动作必须先向用户确认**：推送标签、创建 GitHub Release、推送 gh-pages。本地编译和文件修改可以直接做。
4. **Release 资产与下载站文件都叫 `guozaoke-release-latest.apk`**，而 gradle 产物叫 `guanggoo_github_v{version}_release.apk`。脚本会负责改名并暂存到仓库外，暂存目录固定为 `/tmp/guanggoo-release`（下方统一记为 `$STAGING`），不要在仓库根目录留下临时 APK。所有步骤一律使用 `$STAGING`，不要写其他临时路径。
5. **变更日志每条必须以 新增 / 修复 / 优化 开头，并按这个顺序排列。** 忽略 merge、版本号、README、`.gitignore`、本地配置等纯工程性提交；只写用户可见的功能变化。
6. **downloadUrl 必须是 `https://gh-proxy.org/` + GitHub Release 资产的 `browser_download_url`**，中间不要加空格或换行。
7. **签名配置**：`config/signing.properties` 与 `config/mzreleasekey.jks` 存在时 release 包为正式签名；缺失时 `app/build.gradle` 会退化为 debug 签名，此时要提醒用户不要发布。
8. **JDK**：`app/build.gradle` 为 ButterKnife 添加了 `--add-exports`（JDK 9+ 才支持）。本机默认是 JDK 8，编译前应显式使用 JDK 17：`export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`（Android Studio 自带，已验证为 17.0.11）。若报 `Unrecognized option: --add-exports`，说明仍在用 JDK 8。
9. **gh-pages 更新脚本只改文件，不提交不推送**；提交前必须人工核对 `git diff`。
10. **skill 脚本只在 master 分支存在**，切到 gh-pages 后原路径会消失。必须在切分支前把脚本复制到 `$STAGING/release.py`，后续用该副本运行（脚本会自动从 cwd 反推仓库根目录，也可显式传 `--repo`）。

## 工作流

下面命令默认在仓库根目录执行。先统一定义变量，后续所有步骤都用它：

```bash
STAGING=/tmp/guanggoo-release
mkdir -p "$STAGING"
```

### Step 0：收集信息，向用户确认版本与变更清单

```bash
python3 .workbuddy/skills/guanggoo-android-release/scripts/release.py info
```

输出 JSON 包含：当前分支、是否干净、版本名/版本号/标签、上一版本标签、上一版本之后的提交列表、gh 登录状态。

- 若 `tag_exists: true` 或 `commit_count: 0`，说明该版本已发或没有新变更，**停止**并告知用户。
- 若 `branch` 不是 `master`、工作区不干净、或本地与 `origin/master` 有差异，**停止**并让用户处理。
- 若 `gh_authenticated: false`，提示用户先执行 `gh auth login`。
- 把版本名、标签、上一版本标签和提交列表展示给用户，确认后再往下走。

### Step 1：release 编译 APK

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
python3 .workbuddy/skills/guanggoo-android-release/scripts/release.py build
```

该命令会运行 `./gradlew assembleGithubRelease`，并把产物复制为 `$STAGING/guozaoke-release-latest.apk`，输出 `version_name`、`version_code`、`tag`、`md5`、`apk_staged` 等信息。**保存这些输出，后续步骤要用；`apk_staged` 是 APK 的权威路径。**

### Step 2：整理并校验变更日志

基于 Step 0 的 `commits_since_previous` 判断用户可见变化；必要时用 `git show <hash>` 或 `gh pr view <编号>` 看细节。把结果写成每行一条、不带序号的文件 `$STAGING/changelog.txt`，例如：

```
新增 同步网站投票功能：展示、参与、查看结果
新增 用户详情展示加入时间与签名
修复 收藏功能适配网站 POST + JSON 响应契约
修复 站内搜索适配新版结果结构
优化 个人中心顶部横幅更新为简约风格图片
```

校验格式与排序：

```bash
python3 .workbuddy/skills/guanggoo-android-release/scripts/release.py validate-changelog \
  --file "$STAGING/changelog.txt"
```

不通过就修正文件重跑。输出的 `text` 字段是带 `1. 2. 3.` 序号的版本，直接用作 Release 正文和 `update.json` 的 `changeLog`。

### Step 3：打标签并推送（需用户确认）

```bash
git tag -a v{version_name} -m "v{version_name}" master
git push origin v{version_name}
```

- 只推送标签，不要推送 master（master 应保持与 origin 一致）。
- 打标签前再次核对 `git rev-list HEAD --count` 与 Step 0 一致；若期间有新提交，回到 Step 0 重新来。

### Step 4：创建 GitHub Release（需用户确认）

先用 Step 2 输出的 `text` 写入 `$STAGING/release-notes.txt`（带序号的变更日志），然后：

```bash
gh release create v{version_name} \
  "$STAGING/guozaoke-release-latest.apk" \
  --title "v{version_name}" \
  --notes-file "$STAGING/release-notes.txt" \
  --target master
```

获取 Release 资产的真实下载地址，并拼上代理前缀：

```bash
gh api repos/mzlogin/guanggoo-android/releases/tags/v{version_name} \
  --jq '.assets[] | select(.name=="guozaoke-release-latest.apk") | .browser_download_url'
```

```
DOWNLOAD_URL="https://gh-proxy.org/<上一步输出的 URL>"
```

### Step 5：更新 gh-pages（推送前需用户确认）

**切分支前先把脚本复制到暂存目录**——skill 文件只存在于 master，切到 gh-pages 后原路径就消失了：

```bash
cp .workbuddy/skills/guanggoo-android-release/scripts/release.py "$STAGING/release.py"

git checkout gh-pages
git pull --ff-only origin gh-pages

python3 "$STAGING/release.py" update-gh-pages \
  --version-name {version_name} \
  --version-code {version_code} \
  --changelog-file "$STAGING/changelog.txt" \
  --apk "$STAGING/guozaoke-release-latest.apk" \
  --download-url "$DOWNLOAD_URL"
```

脚本副本会自动从 cwd 反推仓库根目录；若在其他目录下执行，需显式加 `--repo <仓库根目录>`。

脚本会：覆盖 `guozaoke-release-latest.apk`；在 README.md 的 `## 版本说明` 下插入新的 `### v{version_name}` 段落；更新 `update.json` 的 `versionCode`、`versionName`、`downloadUrl`、`changeLog`、`md5`（`forceUpdate` 保持原值，如需改变加 `--force-update true|false`）。

人工核对差异：

```bash
git diff --stat
git diff -- README.md update.json
```

确认无误后提交并推送：

```bash
git add guozaoke-release-latest.apk README.md update.json
git commit -m "发布 v{version_name}"
git push origin gh-pages
```

### Step 6：收尾验证并汇报

```bash
git checkout master
gh release view v{version_name}
git show gh-pages:update.json
```

逐项核对：GitHub Release 存在且带 APK 资产；update.json 的 `md5` 与 Step 1 输出一致、`downloadUrl` 以 `https://gh-proxy.org/` 开头；README.md 含新版本段。最后向用户汇总版本号、标签、Release 链接、下载链接和变更条目。

## 失败处理与回滚

- **编译失败**：先看是不是 JDK 8 的 `--add-exports` 问题；其次确认 `config/signing.properties` 引用的 keystore 路径存在。
- **标签或 Release 已创建、后续步骤失败**：不要擅自删除线上标签或 Release，向用户说明当前进度并征求处理意见。
- **gh-pages 本地改坏但尚未推送**：`git checkout -- README.md update.json guozaoke-release-latest.apk` 丢弃本地改动即可；已推送的回滚需要用户明确同意后再操作。

## 资源

- `scripts/release.py`：发版辅助脚本，子命令 `info` / `build` / `validate-changelog` / `update-gh-pages`。所有输出均为 JSON，便于程序化处理；用 `--help` 查看参数。
- `references/release-contracts.md`：版本号推导、gh-pages 文件格式、Release 资产命名、变更日志撰写规则与历史示例等详细约定。
