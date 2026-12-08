# 过早客网站契约基线与代码链路

> 基线探测时间：2026-12-08。网站随时可能再变，修复前务必用 `scripts/probe_site.py` 复核。

## 当前观测到的真实行为

### 首页 / 主题列表

- `GET https://www.guozaoke.com/` → 200，可匿名访问，HTML 标题「过早客」。
- 主题链接形如 `/t/135230`，首页可见大量 `/t/<id>` 入口。
- 本基线未逐项复核列表项的 DOM 选择器，涉及列表失效时须现场探测。

### 主题详情

- `GET /t/{id}`：未登录时最终 URL 变为 `/login?next=/t/{id}`（跟随重定向后 HTTP 200）。
- 该登录页响应中 `topic-detail`、`J_topicFavorite`、`data-type`、`ui-header`、`topic-reply` 全部 0 命中。
- **登录态下上述选择器全部存在**（`div.topic-detail`、`div.ui-header`、`.J_topicFavorite` 均命中）。因此"选择器消失"往往是登录态失效的连带现象，不要先改选择器。

### 收藏接口（2026-12-08 登录态实测）

- `POST /favorite?topic_id={id}` 与 `POST /unfavorite?topic_id={id}`；实测 GET 同样可用。
- CSRF：xsrf 值必须与 cookie 中 `_xsrf` 一致，缺失/不一致返回 403。传递位置不限——query 参数、form body、`X-XSRFToken` 请求头**三种都可用**（已用 Jsoup 逐一验证）。
- 成功响应：`{"success": 1, "message": "cancel_favorite_success", "favorited": false, "count": 0}`。
- 未登录：`{"success": 0, "message": "user_not_login"}`（HTTP 200）。
- 其他错误码：`topic_not_exist`、`can_not_favorite_your_topic`、`already_favorited`、`not_been_favorited`。
- 主题页按钮：`<a href="/favorite?topic_id=..." class="J_topicFavorite" data-type="favorite">加入收藏</a>`；`data-type=favorite` 表示未收藏，`unfavorite` 表示已收藏。前端把 href 的路径段替换为 `data-type` 后发 POST。

**最大的坑（真正根因）**：响应 `Content-Type: application/json`，而 Jsoup 1.11.3 的 `Connection.execute()` 默认只接受 `text/*`、`application/xml`、`application/xhtml+xml`，遇到 JSON 直接抛 `UnsupportedMimeTypeException`。旧 `FavouriteTask` 未设置 `ignoreContentType(true)`，所以无论 xsrf 怎么传都会走进 catch → 提示"失败"。排查此类"写操作失败"时，**先确认客户端是否允许 JSON 响应类型**，再怀疑 xsrf 或请求方法。

### 历史 API 文档

`docs/guanggoo-api.md` 的收藏章节已在 2026-12-08 更新为当前真实契约；其余章节仍为 2017–2019 年抓包样例，仅作历史参考，不能当作当前契约。

## 功能 → 代码链路

| 功能 | UI 层 | Presenter | Task / 解析层 | 契约常量 / 实体 |
|------|-------|-----------|---------------|-----------------|
| 收藏 / 取消收藏 | `TopicDetailFragment`（`R.id.favorite`、`onFavoriteSucceed/Fail`） | `TopicDetailPresenter.favorite() / unfavorite()` | `FavouriteTask`（POST + X-XSRFToken + JSON 解析）；`GetTopicDetailTask.parseFavorite()`（`.J_topicFavorite` 的 `data-type` 判收藏态） | `ConstantUtil.FAVORITE_URL / UN_FAVORITE_URL`；`Favorite.java`、`FavoriteResponse.java` |
| 主题详情 | `TopicDetailFragment` | `TopicDetailPresenter` | `GetTopicDetailTask` | `TopicDetail.java` |
| 主题列表 | `TopicListFragment` | `TopicListPresenter` | `GetTopicListTask` | `Topic.java`；`ConstantUtil` |
| 评论 | `TopicDetailFragment` | `TopicDetailPresenter` | `GetCommentsTask`、`CommentTask` | `Comment.java` |
| 评论点赞 | `CommentsListAdapter` | `TopicDetailPresenter` | `VoteCommentTask` | `VoteCommentResponse.java` |
| 登录 | `LoginFragment` | `LoginPresenter` | `LoginTask` | `AuthInfoManager`；`PrefsUtil`（`KEY_COOKIE`、`KEY_XSRF`） |
| 消息提醒 | `NotificationsFragment` | `NotificationsPresenter` | `GetNotificationListTask` | `Notification.java` |
| 屏蔽用户 | `BlockedUserListFragment` | `BlockedUserListPresenter` | `BlockUserTask`、`GetBlockedUserListTask` | 相关 entity |
| 发表新主题 | `NewTopicFragment` | `NewTopicPresenter` | `NewTopicTask` | `ConstantUtil` |

## 已知失效模式清单

### 模式 1：登录态失效伪装成 DOM 改版

**症状**：需要登录的页面解析为空，收藏/评论等写操作全部失败。

**排查**：探测 `final_url` 是否为 `/login`，响应体是否为 `user_not_login`。

**修复**：先修登录态（cookie / xsrf 的获取与携带），不要动选择器。

### 模式 2：空 Elements 被当成有效节点（收藏态反向误判）— 已修复

`GetTopicDetailTask` 中 `if (favouriteElement != null)` 对 Jsoup 空 `Elements` 恒为 true；`attr("data-type")` 返回空串，`"" != "favorite"` 成立，于是 `isFavorite()` 被置为 true。

**后果**：未收藏的帖子显示为已收藏，点击后走 `unfavorite()` 分支，进一步失败。

**修复**：改用 `selectFirst()` 并显式判断 null / 空属性，缺失时默认未收藏。解析逻辑已提取为 `GetTopicDetailTask.parseFavorite(Document)` 便于单测。

### 模式 3：只看状态码，200 + success:0 被当成成功 — 已修复

`FavouriteTask` 原在 HTTP 200 或 302 时直接 `successOnUI("成功")`，不解析响应体。

**修复**：新增 `FavoriteResponse extends BaseResponse`（`success`/`message`/`favorited`/`count`），用 Gson 解析并按 `success == 1` 判成功；错误码映射为可读文案。

### 模式 4：JSON 响应被 Jsoup 拒绝（真正根因）— 已修复，真机验证通过（2026-12-08）

原 `FavouriteTask` 提示"失败"的真正原因不是 xsrf 传递方式，而是网站把响应改成了 JSON，而 Jsoup 默认拒绝 `application/json`，抛 `UnsupportedMimeTypeException`。

**实测对照**（Jsoup 1.11.3，同一登录态）：

| 方式 | 结果 |
|------|------|
| GET + query xsrf，**无** ignoreContentType | `UnsupportedMimeTypeException` ❌ |
| GET + query xsrf + ignoreContentType | 200 success ✅ |
| POST + form body xsrf + ignoreContentType | 200 success ✅ |
| POST + `X-XSRFToken` 头 + ignoreContentType | 200 success ✅ |
| POST 完全不带 xsrf | 403 ❌ |

**修复**：`.ignoreContentType(true)` 是必需项；xsrf 传递方式保持与 `VoteCommentTask` 一致的 form body 即可，无需改 header。

**排查顺序**：先确认客户端允许 JSON 响应 → 再确认业务 `success` 字段 → 最后才怀疑 xsrf / 请求方法。

### 模式 5：网站强制登录导致抓取范围收缩

原本匿名的页面现在可能整体跳转到登录页。此时"功能失效"其实是访问范围变化，修复方向是补齐登录态或调整功能可用性，而不是继续适配旧 DOM。
