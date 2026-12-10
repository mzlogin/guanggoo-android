# 发版契约与细节参考

## 仓库与分支

- 仓库：`mzlogin/guanggoo-android`（`git@github.com:mzlogin/guanggoo-android.git`）
- 开发/发版分支：`master`
- 下载站分支：`gh-pages`（由 GitHub Pages 托管，绑定 `mazhuang.org/guanggoo-android`）
- 历史版本标签示例：`v2.4.188`、`v2.3.176`、`v1.0.57`（早期有一个不带 v 的 `2.2.155`，属历史遗留，不要模仿）

## 版本号推导

`app/build.gradle`：

```groovy
def mVersionCode = getVersionCode()   // git rev-list HEAD --count
def mVersionName = mVersionProps['MAJOR_VERSION_NAME'] + "." + mVersionCode
```

`config/version.properties` 当前为 `MAJOR_VERSION_NAME=2.4`。因此标签形如 `v2.4.<commit数>`。

`versionCode` 会随 master 上的提交数增长，**打标签前必须重新计算**；若打包过程中 master 有新增提交，整个过程要重来。

## APK 命名

Gradle 产物（`applicationVariants.all` 中配置）：

```
app/build/outputs/apk/github/release/guanggoo_github_v<versionName>_release.apk
```

例如 `guanggoo_github_v2.4.188_release.apk`。

GitHub Release 资产与 gh-pages 上的文件名统一为：

```
guozaoke-release-latest.apk
```

`scripts/release.py build` 会把 gradle 产物复制为暂存目录下的这个名字，并计算 md5。

## GitHub Release

- 历史 Release 标题与标签同名，如 `v2.4.188`。
- 资产名固定为 `guozaoke-release-latest.apk`。
- 资产下载地址形如：

```
https://github.com/mzlogin/guanggoo-android/releases/download/v2.4.188/guozaoke-release-latest.apk
```

- gh-pages 的 `downloadUrl` = `https://gh-proxy.org/` + 上述完整地址：

```
https://gh-proxy.org/https://github.com/mzlogin/guanggoo-android/releases/download/v2.4.188/guozaoke-release-latest.apk
```

- Release 正文与 `update.json.changeLog` 使用同一份带序号的变更日志，例如：

```
1. 新增 搜索功能
2. 修复 图片上传功能
3. 修复 评论点赞/取消功能
```

## gh-pages 文件结构

`git ls-tree -r --name-only gh-pages` 中的关键文件：`README.md`、`update.json`、`guozaoke-release-latest.apk`、`qrcode.png`、`assets/`、`screenshots/`、`policy.md`、`image-bed-help.md`。

### README.md

下载地址段落固定：

```markdown
## 下载地址

扫码下载

![](https://mazhuang.org/guanggoo-android/qrcode.png)

下载地址

<https://mazhuang.org/guanggoo-android/guozaoke-release-latest.apk>
```

版本说明段落按版本号倒序排列，新版本插在 `## 版本说明` 之后：

```markdown
## 版本说明

### v2.4.200

1. 新增 ...
2. 修复 ...
3. 优化 ...

### v2.4.188

1. 新增 搜索功能
2. 修复 图床、崩溃问题
```

早期版本有“更新说明：”前缀，新版本不需要。

### update.json

```json
{
  "versionCode": 188,
  "versionName": "2.4.188",
  "downloadUrl": "https://cdn.jsdelivr.net/gh/mzlogin/guanggoo-android@gh-pages/guozaoke-release-latest.apk",
  "changeLog": "1. 新增搜索功能\n2. 修复图床、崩溃问题",
  "md5": "84eb8845c1082b7db5455ea4a20ac9ca",
  "forceUpdate": true
}
```

字段说明：

| 字段 | 来源 |
|------|------|
| `versionCode` | `git rev-list HEAD --count` |
| `versionName` | `MAJOR_VERSION_NAME.versionCode` |
| `downloadUrl` | `https://gh-proxy.org/` + Release 资产 `browser_download_url` |
| `changeLog` | 带序号的变更日志，换行用 `\n` |
| `md5` | 新 APK 的 MD5（与 GitHub Release 资产一致） |
| `forceUpdate` | 保留原值；确需改变时传 `--force-update true|false` |

注意：历史 `downloadUrl` 用的是 jsDelivr CDN；本次发版按用户要求改用 gh-proxy 代理 GitHub Release 地址。

## 变更日志撰写规则

1. 范围：上一版本标签到 HEAD（`git log --no-merges <prev>..HEAD`），必要时结合 PR 标题。
2. 每条以 `新增` / `修复` / `优化` 开头，一条一个用户可感知的变化。
3. 排序：先全部“新增”，再“修复”，最后“优化”；同类内按重要性或时间。
4. 忽略：merge commit、版本号修改、README/文档、`.gitignore`、本地配置、纯重构且用户无感的变化。
5. 措辞：中文简洁，尽量保留提交中的具体对象（如“收藏功能”“站内搜索”），避免空泛的“修复若干问题”。
6. 校验脚本会拒绝未加前缀或顺序错误的内容。

### 从真实历史提交整理的示例

`v2.4.188..HEAD` 的提交（节选）：

```
f9e47f9 同步网站投票功能：展示、参与、查看结果
e717ac3 修复review发现的问题：通知头像复用、HTTP错误状态处理
61c48d8 更新个人中心顶部横幅为简约风格图片
b6e5fa8 修复关于我们页跟随系统深色模式导致背景与图标异常
9c50d3b 修复站内搜索：适配新版结果结构
486ef68 修复用户详情：适配网站新版结构，补加入时间与签名展示
05597ae 修复消息提醒：支持新消息类型与时间显示，修复跳转与空正文布局
2716d2f 修复收藏功能：适配网站 POST + JSON 响应契约
284bfe3 remove unuseable download addresses
e6f92fc 忽略 WorkBuddy 本地 memory 目录
```

整理后：

```
新增 同步网站投票功能：展示、参与、查看结果
新增 用户详情展示加入时间与签名
修复 收藏功能适配网站 POST + JSON 响应契约
修复 站内搜索适配新版结果结构
修复 消息提醒支持新消息类型与时间显示，修复跳转与空正文布局
修复 用户详情访问权限提示与关于页深色模式异常
优化 个人中心顶部横幅更新为简约风格图片
```

其中 `e6f92fc`（本地配置）和 `284bfe3`（下载址清理，非用户可见功能）被忽略；多个 review 修复合并为一条。

## 环境与前置条件

- Gradle Wrapper 7.6，AGP 7.4.2，`compileSdk 33` / `targetSdk 36`。
- `app/build.gradle` 对 `JavaCompile` 加了 `--add-exports`，需要 JDK 9+（推荐 JDK 17）。本机默认 JDK 8（jenv 指向 `1.8`），编译前先设置 `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`，该 JDK 已验证可用（17.0.11）。
- 正式签名依赖 `config/signing.properties` 和 `config/mzreleasekey.jks`（均被 `.gitignore` 忽略，但本机存在）。缺失时 release 构建使用 debug 签名，不应发布。
- 需要 `gh` CLI 且已登录（有 release 创建与仓库写权限）。
- 需要 git 能向 `origin` 推送标签和 gh-pages 分支。

## 常用命令速查

```bash
STAGING=/tmp/guanggoo-release
SCRIPTS=.workbuddy/skills/guanggoo-android-release/scripts/release.py

python3 $SCRIPTS info
python3 $SCRIPTS build
python3 $SCRIPTS validate-changelog --file "$STAGING/changelog.txt"

# 切到 gh-pages 前先把脚本复制到暂存目录（skill 文件不在 gh-pages 上）
cp $SCRIPTS "$STAGING/release.py"
git checkout gh-pages
python3 "$STAGING/release.py" update-gh-pages --version-name 2.4.200 --version-code 200 \
  --changelog-file "$STAGING/changelog.txt" \
  --apk "$STAGING/guozaoke-release-latest.apk" \
  --download-url "https://gh-proxy.org/<release asset url>"

git rev-list HEAD --count
git describe --tags --abbrev=0 HEAD
git log --no-merges --oneline v2.4.188..HEAD
gh release create v2.4.200 "$STAGING/guozaoke-release-latest.apk" \
  --title v2.4.200 --notes-file "$STAGING/release-notes.txt" --target master
gh api repos/mzlogin/guanggoo-android/releases/tags/v2.4.200 \
  --jq '.assets[] | select(.name=="guozaoke-release-latest.apk") | .browser_download_url'
```

暂存目录固定为 `/tmp/guanggoo-release`，不要用 `tempfile.gettempdir()`（macOS 上会解析成
`$TMPDIR`，导致脚本与文档里的路径不一致）。`build` 输出的 `apk_staged` 是 APK 的权威路径。
