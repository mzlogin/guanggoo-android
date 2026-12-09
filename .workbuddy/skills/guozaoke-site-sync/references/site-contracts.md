# 过早客网站契约基线与代码链路

> 基线探测时间：2026-12-08。网站随时可能再变，修复前务必用 `scripts/probe_site.py` 复核。

## 当前观测到的真实行为

### 首页 / 主题列表

- `GET https://www.guozaoke.com/` → 200，可匿名访问，HTML 标题「过早客」。
- 主题链接形如 `/t/135230`，首页可见大量 `/t/<id>` 入口。
- 本基线未逐项复核列表项的 DOM 选择器，涉及列表失效时须现场探测。

### 站内搜索（2026-12-09 实测）

- `GET /search?q={keyword}&scope={all|title|topic|reply}`：匿名 HTTP 200 HTML；scope 参数与旧版一致。
- 结果项仍是 `article.result`，但**标题链接从 `h2 a` 改为 `div.gzk-result-head h3 a`**；只认 `h2 a` 会解析出 0 条结果，App 显示"没有找到相关内容"。
- 命中位置 `span.gzk-sr-pill`（在 `div.gzk-result-head` 内，不在 `div.meta`）；节点/作者/时间分别是 `a.gzk-result-node`、`a.gzk-result-author`、`time`；分隔符是 `span.gzk-sr-dot`。因此 `div.meta.ownText().split("·")` 拿不到时间与命中位置，只能作为旧结构兜底。
- 回复命中链接 `/search/reply/{id}` 仍 302 到 `/t/{tid}?p=1#r{id}`，`ResolveUrlTask` 跟随重定向后取最终地址即可。
- 分页 `nav.search-pages a` 文案为「下一页 ›」（旧版「下一页」），必须用 `startsWith("下一页")`；`fixLink()` 已把 href 变成绝对 URL，测试 fixture 仍要兼容相对 URL 回退。
- 修复落点：`GetSearchResultTask.parsePage()/parseArticle()/parseNextPageUrl()` 静态纯 Java 解析 + 本地 HTML fixture 回归测试，兼容新旧两种 DOM。

### 主题详情

- `GET /t/{id}`：未登录时最终 URL 变为 `/login?next=/t/{id}`（跟随重定向后 HTTP 200）。
- 该登录页响应中 `topic-detail`、`J_topicFavorite`、`data-type`、`ui-header`、`topic-reply` 全部 0 命中。
- **登录态下上述选择器全部存在**（`div.topic-detail`、`div.ui-header`、`.J_topicFavorite` 均命中）。因此"选择器消失"往往是登录态失效的连带现象，不要先改选择器。

### 主题投票（2026-12-09 匿名实测）

- **正文只是占位**：投票帖 `GET /t/{id}` 的 HTML 里，投票区在 `div.ui-content` 之外，形如 `<section class="gzk-poll" data-poll-id="135032"><p>正在加载投票…</p></section>`。真实内容由前端 JS（`topic-poll-20261115.js`）异步拉取。App 正文 WebView 只取 `ui-content`，所以必须在 Fragment 单独渲染投票卡片；pollId 从 `section[data-poll-id]` 的 `data-poll-id` 属性取。
- **读取接口**：`GET /api/polls/{pollId}`，响应 `application/json`，形如 `{"ok":true,"data":{...}}`。关键字段：`question`、`options[{position,label,votes,percent}]`、`max_choices`（1 单选/>1 多选）、`public`、`revote`、`results`、`show_results`、`closes_at`、`closed`、`voters`、`mine`（已投 position 数组）、`revision`、`can_vote`、`can_close`（管理员）、`mine`、`logged_in`、`read_only`。匿名实测 `can_vote=false / logged_in=false / mine=[]`，但仍返回完整选项与结果，`show_results=true`。
- **写接口**：`POST /api/polls/{id}/vote`，Header `X-XSRFToken`（cookie `_xsrf` 去引号）+ `Content-Type: application/json`，Body `{"choices":[..],"revision":N}`；撤回传空 `choices`。成功 `ok:true` 并回传最新 data；匿名伪造 xsrf 返回 HTTP 403 + `{"ok":false,"message":"暂时无法完成，请刷新后重试"}`。**判成功必须看 `ok`，不能只看状态码**。
- **状态规则**：`canChange = can_vote && (!mine.length || revote)`；首屏 `mode = mine.length||closed ? results : vote`，`showing = (results) && show_results`。`can_close` 是管理员提前结束投票，App 不实现。
- **Jsoup 注意**：JSON 响应必须 `ignoreContentType(true)`；JSON body 用 `requestBody()` + `method(POST)`。

### 收藏接口（2026-12-08 登录态实测）

- `POST /favorite?topic_id={id}` 与 `POST /unfavorite?topic_id={id}`；实测 GET 同样可用。
- CSRF：xsrf 值必须与 cookie 中 `_xsrf` 一致，缺失/不一致返回 403。传递位置不限——query 参数、form body、`X-XSRFToken` 请求头**三种都可用**（已用 Jsoup 逐一验证）。
- 成功响应：`{"success": 1, "message": "cancel_favorite_success", "favorited": false, "count": 0}`。
- 未登录：`{"success": 0, "message": "user_not_login"}`（HTTP 200）。
- 其他错误码：`topic_not_exist`、`can_not_favorite_your_topic`、`already_favorited`、`not_been_favorited`。
- 主题页按钮：`<a href="/favorite?topic_id=..." class="J_topicFavorite" data-type="favorite">加入收藏</a>`；`data-type=favorite` 表示未收藏，`unfavorite` 表示已收藏。前端把 href 的路径段替换为 `data-type` 后发 POST。

**最大的坑（真正根因）**：响应 `Content-Type: application/json`，而 Jsoup 1.11.3 的 `Connection.execute()` 默认只接受 `text/*`、`application/xml`、`application/xhtml+xml`，遇到 JSON 直接抛 `UnsupportedMimeTypeException`。旧 `FavouriteTask` 未设置 `ignoreContentType(true)`，所以无论 xsrf 怎么传都会走进 catch → 提示"失败"。排查此类"写操作失败"时，**先确认客户端是否允许 JSON 响应类型**，再怀疑 xsrf 或请求方法。

### 消息提醒（2026-12-08 登录态实测）

- `GET /notifications`，未登录会 302 到 `/login?next=%2Fnotifications`。
- 每个条目是 `<div class="notification-item" data-notice-kind="N">`，**`data-notice-kind` 是判定类型的权威字段**：`0`=提到你、`1`=回复了你的主题、`3`=收藏了你的主题、`90`=早点系统提醒（积分管理）。旧页面无此属性，需回退到标题文本判断。
- 标题结构是 `<span class="title">...</span>`，主题类通知的标题里有 `a[href^=/t/]`；**`kind=90` 系统提醒的标题链接是 `/manager/points`，绝不能当成主题**。用户名现在拆成 `a.gzk-legacy-id` + `a.gzk-display-name` 两个链接。
- **`kind=3` 收藏类通知没有 `div.content` 节点**（其他类型有）。旧 App 把 null 正文传给 `HtmlTextView.setHtml()` → NPE 崩溃。解析层必须对缺失正文置空串。
- 头像是 `<a href="/u/xxx"><img class="avatar"></a>`，系统提醒里这个 a 指向用户自己。
- 发送时间在 `<div class="gzk-notice-meta"><time class="muted gzk-notice-time">2026-12-08 00:00</time></div>`；解析时优先取 `time.gzk-notice-time`，回退到普通 `time` 标签，缺失为 null。App 布局用右对齐的 time TextView 展示。
- 修复要点：用 `data-notice-kind` 判类型（保留标题文本 fallback）；正文缺失置空串；标题链接用正则 `.*/t/\\d+.*` 识别（**不能用 `a[href^=/t/]`**，因为 fixLink 已把 href 改成绝对 URL）；adapter 对 user/topic/content 全做 null 防御。
- **产品决定**：主题类（0/1/3）标题显示帖子标题、点击跳帖子；系统提醒（90）不设置跳转链接（对应后台管理功能，不在 App 内打开）。收藏类（3）无正文，adapter 隐藏 content 控件避免空白。

### 用户详情（2026-12-08 登录态实测）

- `GET /u/{username}`，容器 `div.user-page .profile .ui-header` 仍在。
- **编号与加入时间的 class 被删了**：旧结构 `<div class="number">过早客第11554号成员</div><div class="since">入住于2016-11-11</div>`；新结构 `<div class="user-number"><span>第11554号成员</span><span>·<time datetime="2016-11-11">2016-11-11</time>加入</span></div>`。旧 `.number`/`.since` 选择器取到空串，`UserProfile.isValid()` 判失败 → "获取用户资料出错"。修复：user-number 下有 span 时取第一个 span 为 number、time 标签文本（或 datetime 属性）为 since；否则回退旧 .number/.since。
- 头像 `img.avatar`、用户名 `div.username` 仍可用；用户名新增 `div.gzk-legacy-id` + `a.gzk-display-name` 拆分。
- **个人签名**：新版在 header 内 `<p class="gzk-card-signature" title="签名文本">签名文本</p>`。部分用户没有该节点（签名可空）；文本为空时回退 `title` 属性。App 在 `UserProfile.signature` 承接，`UserProfileFragment` 中为空则隐藏签名行。旧的 2017 页面无此节点。
- **展示注意**：`since` 解析出来后必须在 `UserProfileFragment.setViewData()` 里绑定视图，否则「解析成功但 UI 不显示」（本次就是只解析未展示的问题）。新结构 since 是纯日期，展示时加「加入于 」前缀；旧结构文本自带「入住于」则不重复加。
- **列表可访问性的权威信号（2026-12-09 登录/匿名实测均一致）**：右侧 `div.usercard .status` 的数字是否可点，直接反映对应列表是否有访问权限：
  - 可访问：`div.status-topic/reply/favorite > strong > a[href="/u/{name}/topics|replies|favorites"]`。
  - 不可访问：`strong > span.text-muted[title="主题列表未公开"]`（回复/收藏同理），无 `<a>`。
  - `status-reputation` 的信用数字永远不是链接，不参与判断。
  - App 在 `GetUserProfileTask.parseListAccessibility()` 提前解析到 `UserProfile.isTopicsAccessible/isRepliesAccessible/isFavoritesAccessible`，Fragment 将对应入口置灰、隐藏箭头、显示「未公开」并禁止点击；统计卡片缺失时默认可访问，避免误伤旧页面。
- **关注按钮换了 class**：新结构 `<span class="label gzk-profile-follow gzk-profile-action"><a href="/f/user/xxx">+关注</a></span>`，已关注为「取消关注」。旧的 `span.label-success` 现在被「在线」状态占用，不能再用它判关注（会把在线误判）。修复：优先 `span.gzk-profile-follow`。
- **屏蔽控件（2026-12-08 登录态实测，管理员 mzlogin 视角）**：
  - 未屏蔽：`<strong><a href="/u/{数字id}/block">屏蔽此帐号</a></strong>`。
  - 已屏蔽：`<strong>此帐号已屏蔽, <a href="/u/{数字id}/unblock">解除</a></strong>`——注意链接文本是「解除」不是「取消屏蔽」，且整句含「已屏蔽」。
  - 管理员视角会**同时**出现三个 `.self-introduction` 块：禁用此帐号（`/u/{id}/disable`）、删除用户（JS `deleteUser()`）、以及上面的屏蔽控件。普通用户视角只有屏蔽控件一个块。App 只实现普通用户的屏蔽/解除（`/block`、`/unblock`），**不做**禁用/删除。
  - 判定必须用**正面识别**：含「已屏蔽」或 `a[href$=/unblock]` → 已屏蔽；a 文本「屏蔽此帐号」或 `a[href$=/block]` → 未屏蔽；管理员的禁用/删除块跳过。**不要**用「找不到屏蔽此帐号就默认已屏蔽」的反向推断——管理员看自己时没有屏蔽控件，会被误判为已屏蔽。
  - `BlockUserTask` 用 `profile.getNumber()` 去掉非数字得到 id（如「第11554号成员」→ 11554）拼 `/u/{id}/block|unblock`，GET 后重新拉资料按 `isBlocked()` 校验成败。
- 排查要点：用户详情报"获取用户资料出错/数据为空"时，先逐字段对照 `isValid()` 依赖的 avatar/url/username/since/number，找出被改名的 class。

### 用户主题/回复列表的访问权限（2026-12-09 登录态实测）

- 有的用户设置了列表访问权限（实例：`/u/78362`）。其个人详情页 `/u/{id}` 里有提示：`<div class="ui-content text-muted">该用户已设置主题列表的访问权限。</div>` 和「…回复列表…」。
- 访问 `GET /u/{id}/topics`、`GET /u/{id}/replies` 时，无论登录与否都返回 **HTTP 403**（不是 200/302），响应体是一份完整 HTML 错误页，含 `<p class="text-muted">该用户已设置主题列表的访问权限。</p>`（回复页对应「回复列表」）。
- Jsoup `get()` 默认对 403 抛 `HttpStatusException`，导致 App 只能报笼统的「获取主题列表失败/获取回复列表失败」。
- 修复：`GetTopicListTask`/`GetReplyListTask` 改用 `ignoreHttpErrors(true).execute()` 读取 403 响应体，`AccessDeniedUtil.extractMessage()` 从中提取「该用户已设置…访问权限。」作为失败文案（先查 `p.text-muted`，再退回正则 `该用户已设置[^。]{0,30}访问权限`）。网络异常仍按原失败路径处理。
- UI：`TopicListFragment.onGetTopicListFailed` 把空视图文案从固定「暂无内容」改为真实 msg，避免误以为真的没内容；`ReplyListFragment` 用 Toast 显示 msg。
- 排查要点：列表页报「获取失败」先确认 HTTP 状态码；403/404 这类错误页要读响应体里的文案，不要只靠状态码。

### 历史 API 文档

`docs/guanggoo-api.md` 的收藏章节已在 2026-12-08 更新为当前真实契约；其余章节仍为 2017–2019 年抓包样例，仅作历史参考，不能当作当前契约。

## 功能 → 代码链路

| 功能 | UI 层 | Presenter | Task / 解析层 | 契约常量 / 实体 |
|------|-------|-----------|---------------|-----------------|
| 收藏 / 取消收藏 | `TopicDetailFragment`（`R.id.favorite`、`onFavoriteSucceed/Fail`） | `TopicDetailPresenter.favorite() / unfavorite()` | `FavouriteTask`（POST + X-XSRFToken + JSON 解析）；`GetTopicDetailTask.parseFavorite()`（`.J_topicFavorite` 的 `data-type` 判收藏态） | `ConstantUtil.FAVORITE_URL / UN_FAVORITE_URL`；`Favorite.java`、`FavoriteResponse.java` |
| 主题详情 | `TopicDetailFragment` | `TopicDetailPresenter` | `GetTopicDetailTask` | `TopicDetail.java` |
| 主题投票 | `PollView`（`view_poll.xml`）+ `TopicDetailFragment.initPoll()` | `TopicDetailPresenter.getPoll() / votePoll()` | `GetPollTask`（GET）、`VotePollTask`（POST JSON + X-XSRFToken）；`GetTopicDetailTask.parsePollId()`（`section[data-poll-id]`） | `ConstantUtil.POLL_URL / VOTE_POLL_URL`；`Poll.java`（含状态判断）、`PollResponse.java` |
| 主题列表 | `TopicListFragment` | `TopicListPresenter` | `GetTopicListTask` | `Topic.java`；`ConstantUtil` |
| 站内搜索 | `SearchFragment` / `SearchResultFragment` | `SearchPresenter` / `SearchResultPresenter` | `GetSearchResultTask`（`parsePage()` 静态解析）；`ResolveUrlTask`（回复命中跳转） | `SearchResult.java`、`SearchResultPage.java`；`ConstantUtil.SEARCH_RESULT_URL` |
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
