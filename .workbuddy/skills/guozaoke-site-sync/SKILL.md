---
name: guozaoke-site-sync
description: 当 guozaoke.com 网站改版导致 guanggoo-android 客户端功能失效（例如收藏/评论/点赞/登录提示失败、列表解析为空、页面改版后功能不可用），或需要把网站新功能同步到 App 时使用。提供从探测网站真实现状、对比 API 文档基线、定位失效点，到修复网络层与解析层、补回归测试、更新文档的完整流程。
agent_created: true
---

# 过早客网站同步与失效修复

## Overview

guanggoo-android 是过早客（guozaoke.com）的第三方 Android 客户端。网站没有官方 API，App 通过 Jsoup 解析 HTML、并模仿浏览器抓包请求来"模拟 API"。`docs/guanggoo-api.md` 记录的是抓包快照，不是稳定契约。因此网站前端或服务端一改，App 就会静默失效。

本 skill 把"网站变更 → App 修复"固化成可重复的排查与修复流程，并以真实探测数据作为基线。

## 何时使用

- 用户报告某功能"提示失败"、"没反应"、"数据为空"、"按钮状态不对"。
- 用户要求把网站的新功能或新页面同步到 App。
- 需要核查网站契约是否已经漂移（定期体检）。

## 先记住这几条（血泪教训）

1. **先探测，后改代码。** 不要凭旧文档猜网站行为，先用 `scripts/probe_site.py` 抓当前真实响应。
2. **永远不要只信 HTTP 状态码。** 网站现在会在 HTTP 200 里返回 `{"success": 0, "message": "..."}`。判成功必须同时校验响应体的 `success` 字段。
3. **选择器找不到 ≠ 相反状态。** Jsoup 的 `select()` 返回空 `Elements` 而不是 `null`，`if (elements != null)` 恒真，`attr()` 返回空串。把空串误判为"已收藏"这类反向状态，是本项目真实发生过的 bug。
4. **先排除登录态问题。** 网站现在会把未登录的主题详情请求 302 到 `/login?next=...`。解析到登录页时任何选择器都会落空，看起来像 DOM 改版，实际可能是 cookie 过期或 xsrf 失效。
5. **写操作报"失败"时，先查响应类型再查 xsrf。** Jsoup 的 `execute()` 默认拒绝 `application/json`，抛 `UnsupportedMimeTypeException`。网站把写操作响应改成 JSON 后，即使请求完全正确也会走进 catch。修复需要 `.ignoreContentType(true)`；xsrf 放 query / form body / header 都可以，只要值与 cookie 一致。
6. **改一处，测一处。** 每个修复都要补一个基于本地 HTML fixture 的 JUnit 回归测试，单测不访问网络。
7. **fixture 要模拟 `fixLink()` 后的 URL 形态。** `BaseTask.fixLink()` 会把所有相对链接（`/t/123`）改写成绝对 URL（`https://www.guozaoke.com/t/123`）再交给解析器。所以 `a[href^=/t/]` 这类只匹配相对路径的选择器在单测（相对 URL）里通过、真机（绝对 URL）上却永远失效。要么用正则匹配路径（如 `.*/t/\\d+.*`），要么在 fixture 里也模拟 fixLink。本项目消息提醒的"点标题跳错用户页"就是这么来的。
8. **403/404 错误页要读响应体文案。** 网站对用户设置的访问权限返回 HTTP 403，但响应体是完整 HTML，里面有准确提示（「该用户已设置主题列表的访问权限。」）。Jsoup `get()` 默认对 403 抛 `HttpStatusException`，文案就丢了，只剩笼统的"获取失败"。用 `ignoreHttpErrors(true).execute()` 读响应体再提取提示。本项目用户主题/回复列表就是这么修的。
8. **"显示整句 + 点击跳用户页"多半是解析走了兜底分支。** 当主题链接没识别出来时，解析器会退化成"显示完整标题 + 取第一个 a（往往是用户主页）"。看到这种症状，先查主题链接识别，而不是改点击逻辑。

## 工作流

### Step 1：把用户描述映射成代码链路

读取 `references/site-contracts.md` 的"功能 → 代码链路"表，定位该功能的四层：UI（Fragment）→ Presenter → Task（网络/解析）→ Entity / ConstantUtil（契约）。

以收藏为例：`TopicDetailFragment` → `TopicDetailPresenter.favorite()` → `FavouriteTask` → `ConstantUtil.FAVORITE_URL`；而收藏态的解析在 `GetTopicDetailTask`。两处都可能各自失效，必须分别检查。

### Step 2：探测网站真实现状

运行探测脚本（详见脚本 `--help`）：

```bash
python3 <skill目录>/scripts/probe_site.py https://www.guozaoke.com/t/135230 \
  --selectors ".J_topicFavorite,div.topic-detail,div.ui-header"
```

对写操作接口（收藏、点赞、评论等），在未登录状态下探测是安全的——服务端会返回 `user_not_login`，不会真的改数据。记录四项：

- HTTP 状态码与最终 URL（是否被赶到 `/login`）。
- 响应体类型（HTML / JSON）与 `success` / `message` 字段。
- 关键 CSS 选择器是否还存在。
- 若必须登录态才能看到真实响应，向用户索取 cookie，或从 App 的 `PrefsUtil` 键 `KEY_COOKIE` / `KEY_XSRF` 推导需要携带的字段。**不要猜测或伪造会话，也不要把用户 cookie 写入仓库或日志。**

### Step 3：对比基线，判定失效类型

把 Step 2 的结果与 `references/site-contracts.md` 的基线快照、`docs/guanggoo-api.md` 的历史样例对比，归入三类之一：

| 类型 | 典型症状 | 主要修复位置 |
|------|----------|--------------|
| A. 登录态 / CSRF | 302 到 `/login`；JSON `user_not_login`；403 | `LoginTask`、`AuthInfoManager`、`PrefsUtil`、Task 的 cookie/xsrf 处理 |
| B. DOM 结构变化 | 选择器 0 命中；解析出空对象 | 对应 `*Task` 的 Jsoup `select()` |
| C. 接口契约变化 | URL / 方法 / 参数 / 响应体变了 | `ConstantUtil`、Task 的 `data()` / `method()` / 成功判定 |

注意：这三类经常叠加。收藏功能当前就是"A + B + C"叠加——主题页要求登录、旧选择器消失、接口改为 JSON 体表达成败。

### Step 4：修复

按类型处理：

- **判成功逻辑**：解析响应体 JSON 的 `success` 字段，不要只看 `statusCode()`。对 `user_not_login` 给出明确文案并引导重新登录，而不是笼统的"失败"。
- **选择器**：用当前页面 HTML 重新定位节点；用 `selectFirst()` + 显式 null 判断，空节点返回安全默认值。绝不用 `if (elements != null)` 判断命中。
- **契约**：更新 `ConstantUtil` 常量和 Task 的请求方法/参数；若网站改用 POST，注意 `_xsrf` 的传递位置（请求参数 vs Header）。
- **保持兼容**：尽量同时兼容新旧两种结构（多个选择器 fallback），网站再次微调时不会立刻崩。

### Step 5：补回归测试

在 `app/src/test/java/org/mazhuang/guanggoo/` 下，参照 `ParsingRobustnessTest.java`，用字符串 HTML fixture 写 JUnit 测试，覆盖：新结构、旧结构、空节点、缺字段。禁止在单测里访问网络。

### Step 6：更新文档

把 `docs/guanggoo-api.md` 中对应接口的抓包样例更新为当前真实响应，并标注探测日期；同步更新 `references/site-contracts.md` 的基线快照。

### Step 7：验证

```bash
./gradlew :app:testGithubDebugUnitTest
```

JDK 17 下 ButterKnife 依赖 `app/build.gradle` 里已有的 javac `--add-exports` 配置，不要删除。

## 资源

- `scripts/probe_site.py`：探测 URL 的状态码、重定向、响应体与选择器命中情况，输出 JSON。
- `references/site-contracts.md`：当前网站契约基线快照、功能到代码的链路映射、已知失效模式清单。
