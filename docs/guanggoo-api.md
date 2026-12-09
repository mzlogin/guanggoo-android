# 过早客 API 列表

<!-- vim-markdown-toc GFM -->

* [登录](#登录)
* [获取主题列表](#获取主题列表)
* [主题详情](#主题详情)
* [获取节点列表](#获取节点列表)
* [评论](#评论)
* [个人信息页](#个人信息页)
    * [发表过的主题列表](#发表过的主题列表)
    * [回复列表](#回复列表)
    * [收藏列表](#收藏列表)
* [收藏](#收藏)
    * [收藏主题](#收藏主题)
    * [取消收藏](#取消收藏)
* [发表新主题](#发表新主题)
* [评论点赞](#评论点赞)
* [关注/取消关注](#关注取消关注)
* [消息提醒](#消息提醒)
    * [判断是否有新消息提醒](#判断是否有新消息提醒)
    * [消息提醒列表](#消息提醒列表)
* [屏蔽](#屏蔽)
    * [已屏蔽用户列表](#已屏蔽用户列表)
    * [判断是否屏蔽了某用户](#判断是否屏蔽了某用户)
    * [屏蔽用户](#屏蔽用户)
    * [取消屏蔽](#取消屏蔽)

<!-- vim-markdown-toc -->

## 登录

## 获取主题列表

默认排序：<https://www.guozaoke.com/>

最新话题：<https://www.guozaoke.com/?tab=latest>

精华主题：<https://www.guozaoke.com/?tab=elite>

节点主题列表：<https://www.guozaoke.com/node/xxxxx>

## 主题详情

URL: <https://www.guozaoke.com/t/25804>

## 主题投票（2026-12-09 实测）

投票帖示例：<https://www.guozaoke.com/t/135032>。主题正文 HTML 里只有一个占位节点，真实内容由前端 JS 异步拉取：

```html
<div class="ui-content"><p>你吃过的热干面，哪一家更好吃呢</p></div>
<section class="gzk-poll" data-poll-id="135032" aria-label="主题投票">
  <p role="status">正在加载投票…</p>
</section>
```

App 从 `section[data-poll-id]` 取 `data-poll-id`（就是 pollId，通常等于 topicId）。注意投票区在 `div.ui-content` 之外，正文 WebView 只加载 `ui-content` 的 outerHtml，所以必须在 Fragment 里单独渲染投票卡片。

前端 JS：`/static/js/topic-poll-20261115.js?v=2`，接口一律 JSON（`Accept: application/json`）。

### 读取投票

GET <https://www.guozaoke.com/api/polls/135032>，响应 `application/json`：

```json
{"ok": true, "data": {
  "question": "哪一家的热干面更好吃？",
  "options": [
    {"position": 1, "label": "德华楼", "votes": 22, "percent": 11.0},
    {"position": 5, "label": "其他", "votes": 91, "percent": 45.5}
  ],
  "max_choices": 1, "public": false, "revote": true,
  "results": "always", "show_results": true,
  "closes_at": 1797327720, "closed": false, "voters": 200,
  "mine": [], "revision": 1, "can_vote": false, "can_close": false,
  "server_now": 1796826790, "logged_in": false
}}
```

字段说明：
- `mine`：当前用户已投的 position 数组，空数组表示未投票（未登录时恒为空）。
- `max_choices`：1 为单选，>1 为多选。
- `can_vote`：是否可投票。未登录时为 false，但匿名仍可查看结果。
- `revote`：是否允许改票 / 撤回。`canChange = can_vote && (!mine.length || revote)`。
- `show_results` / `results`：结果是否可见、是否延后到结束（`after_close`）。
- `revision`：乐观锁版本号，提交投票/改票/撤回必须原样带回，否则服务端拒绝。
- `can_close`：**管理员**提前结束投票的权限，App 端不实现。
- `closed` / `closes_at`：是否已结束、截止 Unix 秒（前端据此倒计时）。
- `public`：`true` 公开投票（可见头像/昵称/选择），`false` 匿名投票。

首屏展示规则（对齐前端 JS）：`mode = mine.length || closed ? 'results' : 'vote'`；`showing = mode === 'results' && show_results`。即已投票或已结束时直接显示结果，否则显示投票选项；有 `show_results` 且当前不在结果态时可点「查看结果」。

### 参与 / 修改 / 撤回投票

POST <https://www.guozaoke.com/api/polls/135032/vote>

- Header：`Accept: application/json`、`Content-Type: application/json`、`X-XSRFToken`（取 cookie `_xsrf`，去掉可能的引号）
- Cookie：需带登录态 cookie（含 `_xsrf`）
- Body：`{"choices":[1,3],"revision":1}`；撤回投票传 `{"choices":[],"revision":N}`
- 响应同读取接口：成功 `{"ok":true,"data":{...最新投票状态...}}`，失败 `{"ok":false,"message":"..."}`（匿名伪造 xsrf 实测返回 HTTP 403 + 该 JSON，`message` 为「暂时无法完成，请刷新后重试」）

判成功必须校验 `ok` 字段，不能只看 HTTP 状态码。

### 参与者列表（App 未实现）

GET `/api/polls/{id}/voters?option={position}&after={next}`，返回该选项的投票用户头像/昵称，前端用于「查看参与者」。

## 获取节点列表

使用 GET 方法访问 <https://www.guozaoke.com/nodes>。

```html
<div class="nodes-cloud ...">
...
    <ul>
        <li>
            <label for>生活百科</label>
            <span class="nodes">
                <a href="/node/house">楼市房产</a>
                ...
            </span>
        </li>
        ...
    </ul>
...
</div>
```

## 站内搜索

2026-12-09 实测：`GET <https://www.guozaoke.com/search?q={关键词}&scope={all|title|topic|reply}>`，匿名可访问，HTTP 200 HTML。结果项结构：

```html
<article class="result">
  <div class="gzk-result-head">
    <h3><a href="/t/3918?p=1">Android开发工程师极速养成计划</a></h3>
    <span class="gzk-sr-pill">主题正文</span>
  </div>
  <p class="excerpt"><mark>Android</mark>开发工程师养成计划</p>
  <div class="meta">
    <a class="gzk-result-node" href="/node/IT">IT技术</a>
    <span class="gzk-sr-dot">·</span>
    <a class="gzk-result-author" href="/u/P2P">P2P</a>
    <span class="gzk-sr-dot">·</span>
    <time>2015-05-05 15:47:09</time>
  </div>
</article>
```

- 标题链接已从旧版 `h2 a` 改为 `div.gzk-result-head h3 a`，只认旧选择器会解析出 0 条结果。
- 命中位置在 `span.gzk-sr-pill`；节点/作者/时间分别是 `a.gzk-result-node`、`a.gzk-result-author`、`time`。分隔符是 `span.gzk-sr-dot`，`div.meta.ownText()` 不再包含时间和命中位置。
- 回复命中链接仍是 `/search/reply/{id}`，访问后 302 到 `/t/{tid}?p=1#r{id}`；App 先跟随重定向拿到主题地址再打开。
- 分页在 `nav.search-pages a`，当前文案是「下一页 ›」（旧版是「下一页」），需用前缀匹配而不是全等。

## 评论

给主题 <https://www.guozaoke.com/t/25804> 评论 `太感动了……`。

**Request**

```
POST /t/25804 HTTP/1.1
Host: www.guozaoke.com
Content-Length: 111
Cache-Control: max-age=0
Origin: https://www.guozaoke.com
Upgrade-Insecure-Requests: 1
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_12_6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/61.0.3163.100 Safari/537.36
Content-Type: application/x-www-form-urlencoded
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8
Referer: https://www.guozaoke.com/t/25804
Accept-Encoding: gzip, deflate
Accept-Language: zh-CN,zh;q=0.8,en;q=0.6
Cookie: _xsrf=c449edebf6e442c5805ddf8d532770bd; verification="YTIxZTQwNDNlZDUyYmUwN2ZkMzQyYWI5NmNiNjdkODg0ODk1MWU4NGRhZjQ0MWYwMGM4MmRmNzliNGRmY2FkNA==|1506434801|958c9c6b5a47ee05bedbe085525b991f11098948"; session_id="YmY2OTM5NTlhYzI4ZTBmZTU0ZmJlOTBjMGVlYzYyOTY0ZDM2ZWVjNDAxNmU1NDU4ZDkwMGU4MzhhY2M4YzU2Ng==|1506434801|35ce40e8d515393026f726a996352bf580932a16"; user="MTE1NTQ=|1506434801|0809d1c35277d991395b664de4056e86f74c8e38"; _gat=1; Hm_lvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1506434797; Hm_lpvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1506434921; _ga=GA1.2.211778315.1506434797; _gid=GA1.2.1607821281.1506434797

tid=25804&content=%E5%A4%AA%E6%84%9F%E5%8A%A8%E4%BA%86%E2%80%A6%E2%80%A6&_xsrf=c449edebf6e442c5805ddf8d532770bd
```

**Response**

```
HTTP/1.1 302 Found
Date: Tue, 26 Sep 2017 14:09:01 GMT
Content-Type: text/html; charset=UTF-8
Content-Length: 0
Connection: keep-alive
Location: /t/25804#reply3
Server: TornadoServer/3.2
```

## 个人信息页

URL: <https://www.guozaoke.com/u/mzlogin>

可以从其它页面获取到。

获取用户基本信息：

```html
<div class="user-page">
    <div class="profile container-box">
        <div class="ui-header">
            <a href="/u/mzlogin">
                <img src="http://cdn.guozaoke.com/static/avatar/54/m_2fad3826-a776-11e6-a0b7-00163e020f08.png" alt="" class="avatar">
            </a>
            <div class="username">mzlogin</div>
            <div class="website"><a href="http://mazhuang.org">http://mazhuang.org</a></div>
            <div class="user-number">
                <div class="number">过早客第11554号成员</div>
                <div class="since">入住于2016-11-11</div>
            </div>
            <!-- 2026-12-08 起改为下面的结构，.number/.since 这两个 class 已删除：
            <div class="user-number">
              <span>第11554号成员</span>
              <span>· <time datetime="2016-11-11">2016-11-11</time>加入</span>
            </div>
            新增个人签名节点（可空，部分用户没有）：
            <p class="gzk-card-signature" title="微信公众号：闷骚的程序员">微信公众号：闷骚的程序员</p>
            关注按钮也从 span.label-success 改为
            <span class="label gzk-profile-follow gzk-profile-action"><a href="/f/user/xxx">+关注</a></span>，
            因为 label-success 现在被「在线」状态占用。 -->
        </div>
        <div class="ui-content">
            <dl>
                <dt>ID</dt>
                <dd>mzlogin</dd>
            </dl>
            <dl>
                <dt>昵称</dt>
                <dd>mzlogin</dd>
            </dl>
            <dl>
                <dt>Email</dt>
                <dd>mzlo***@qq.com</dd>
            </dl>
            <dl>
                <dt>Blog</dt>
                <dd><a href="http://mazhuang.org">http://mazhuang.org</a></dd>
            </dl>
        </div>
    </div>
</div>
```

获取用户活动统计：

```html
<div class="usercard container-box">
    <div class="ui-content">
        <div class="status status-topic">
            <strong><a href="/u/mzlogin/topics">0</a></strong> 主题
        </div>
        <div class="status status-reply">
            <strong><a href="/u/mzlogin/replies">15</a></strong> 回复
        </div>
        <div class="status status-favorite">
            <strong><a href="/u/mzlogin/favorites">1</a></strong> 收藏
        </div>
        <div class="status status-reputation">
            <strong>0</strong> 信用
        </div>
    </div>
</div>
```

展示在用户个人信息页的基本信息这些就够了，发表过的主题列表和回复列表只显示数量，另外用页面单独列出，参考 <https://github.com/shitoudev/v2ex>。

2026-12-09 复核：统计数字是否为链接，直接代表该列表是否开放访问权限。可访问时如上为 `<a href="/u/{name}/topics">`；用户关闭权限后（实例 `/u/78362`）变成：

```html
<div class="status status-topic">
    <strong><span class="text-muted" title="主题列表未公开">3</span></strong> 主题
</div>
<div class="status status-reply">
    <strong><span class="text-muted" title="回复列表未公开">147</span></strong> 回复
</div>
<div class="status status-favorite">
    <strong><span class="text-muted" title="收藏列表未公开">0</span></strong> 收藏
</div>
```

此时访问对应列表 URL 会返回 HTTP 403。App 仅凭用户详情页即可提前判断并禁用入口，不必先发一次注定失败的请求。

### 发表过的主题列表

URL: <https://www.guozaoke.com/u/mzlogin/topics>

> 2026-12-09 实测补充：部分用户（如 `/u/78362`）设置了列表访问权限，访问其
> `/u/{id}/topics`、`/u/{id}/replies` 会返回 **HTTP 403**，响应体是一份完整 HTML 错误页，
> 含 `<p class="text-muted">该用户已设置主题列表的访问权限。</p>`（回复页为「回复列表」）。
> 个人详情页 `/u/{id}` 里也有对应提示。App 应读取 403 响应体把这句提示展示给用户，
> 而不是笼统报「获取列表失败」。

### 回复列表

URL: <https://www.guozaoke.com/u/mzlogin/replies>

```html
<div class="replies-lists ...">
    ...
    <div class="ui-content">
        <div class="reply-item">
            <div class="main">
                <span class="title">
                    回复了 dc2012ms 创建的主题
                    <a href="/t/25910">光谷是真心好！！！</a>
                </span>
                <div class="content">
                    <p>这几天不知道怎么样了</p>
                </div>
            </div>
        </div>
        <div class="reply-item">
            ...
        </div>
        ...
    </div>

    <div class="ui-footer">
        ...
        <ul class="pagination">
            <li class="disabled">
                <a href="/u/mzlogin/replies?p=1">上一页</a>
            </li>
            <li class="active">
                <a href="javascript:;">1</a>
            </li>
            ...
        </ul>
        ...
    </div>
</div>
```

### 收藏列表

URL: <https://www.guozaoke.com/u/mzlogin/favorites>

## 收藏

> 契约更新于 2026-12-08：收藏/取消收藏响应已改为 **JSON**。
> 关键坑：响应 `Content-Type` 是 `application/json`，Jsoup 的 `execute()` 默认会抛 `UnsupportedMimeTypeException`，必须 `ignoreContentType(true)` 才能拿到响应——这是旧代码一直提示「失败」的真正原因。
> 实测 GET / POST、xsrf 放 query / form body / `X-XSRFToken` 头均能成功，只要 xsrf 值与 cookie 中一致；失败仅因 xsrf 缺失或与 cookie 不一致（403）。

主题页上的按钮结构：

```html
<a href="/favorite?topic_id=135230" class="J_topicFavorite" data-type="favorite">加入收藏</a>
```

`data-type` 为 `favorite` 表示当前未收藏；为 `unfavorite` 表示当前已收藏。
前端点击时把 href 中的路径段替换为 `data-type` 对应的值，然后发起 POST。

### 收藏主题 / 取消收藏

**Request**

```
POST /favorite?topic_id=135230 HTTP/1.1      # 收藏
POST /unfavorite?topic_id=135230 HTTP/1.1   # 取消收藏
Host: www.guozaoke.com
Accept: application/json, text/javascript, */*; q=0.01
Content-Type: application/x-www-form-urlencoded
Cookie: ...; _xsrf=<cookie 中的原值>; ...
Referer: https://www.guozaoke.com/t/135230

_xsrf=<与 cookie 中 _xsrf 相同的值>       # form body
```

要点：

- xsrf 值必须与 cookie 中的 `_xsrf` 一致，缺失或不一致返回 403。
- 传递位置不限：query 参数、form body、`X-XSRFToken` 请求头均可（实测三种都成功）。
- 前端用的是 `X-XSRFToken` 头；本项目沿用 `VoteCommentTask` 的 form body 方式，保持一致。

**Response**

```
HTTP/1.1 200 OK
Content-Type: application/json; charset=UTF-8

{"success": 1, "message": "cancel_favorite_success", "favorited": false, "count": 0}
```

字段说明：

| 字段 | 说明 |
|------|------|
| success | 1 表示成功，0 表示业务失败 |
| message | 成功或失败码，如 `favorite_success`、`cancel_favorite_success`、`user_not_login`、`already_favorited`、`not_been_favorited`、`can_not_favorite_your_topic`、`topic_not_exist` |
| favorited | 操作后的收藏状态 |
| count | 操作后的收藏人数 |

CSRF 校验失败时返回 `403: Forbidden`（HTML），未登录时返回 `{"success": 0, "message": "user_not_login"}`（HTTP 200）。

## 发表新主题

**Request**

比如向「汤逊湖」节点发表新主题：

```
POST /t/create/water HTTP/1.1
Host: www.guozaoke.com
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8
Accept-Encoding: gzip, deflate
Accept-Language: zh-cn
Content-Type: application/x-www-form-urlencoded
Origin: https://www.guozaoke.com
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_12_6) AppleWebKit/604.1.38 (KHTML, like Gecko) Version/11.0 Safari/604.1.38
Connection: keep-alive
Upgrade-Insecure-Requests: 1
Referer: https://www.guozaoke.com/t/create/water
Content-Length: 392
Cookie: session_id="ZWY4NjQ5ZWIyZDYxNmMwYmJlYThhYjc4N2U3NTg0MDJjM2Y5MDgyNzFiNjgyNDAzZmUyOTYyZDQ5ZWFiOTMwOQ==|1507450364|cfc142508ad48aa5d8a30f0024bf3cb9183a2a56"; user="MjI3OTk=|1507450364|916f75319cd3777a44262f6ce288a9eadb506120"; verification="Y2VkZGU3MGExZTEzNDM4M2RlMTEwM2QyNWU4NmZjMzRiZTk0MGVkMzY1ODVlOTcxMjVhMDg0YjgxYjNlMTdhNg==|1507450364|8d10c5e88e426f98f8fcf43073e1169fce22e229"; _xsrf=5f4c4ebdf42d423fa296649d83d3560e; Hm_lpvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1507450519; Hm_lvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1506702379,1507085489,1507176778,1507275950; _ga=GA1.2.497625709.1478803477; _gid=GA1.2.652948611.1507390198

title=%E5%81%87%E6%9C%9F%E8%BF%9B%E5%BA%A6%E6%9D%A1%E5%90%9B%E5%B0%B1%E8%A6%81%E9%98%B5%E4%BA%A1%E4%BA%86%EF%BC%8C%E5%A4%A7%E5%AE%B6%E4%BC%99%E8%BF%99%E4%BC%9A%E5%84%BF%E5%BF%83%E6%83%85%E5%A6%82%E4%BD%95%EF%BC%9F&content=RT%EF%BC%8C%0D%0A%0D%0A%E5%8F%8D%E6%AD%A3%E6%88%91%E7%9C%9F%E7%9A%84%E5%A5%BD%E6%83%B3%E5%86%8D%E7%98%AB%E5%87%A0%E5%A4%A9%E3%80%82&_xsrf=5f4c4ebdf42d423fa296649d83d3560e
```

**Response**

```
HTTP/1.1 302 Found
Date: Sun, 08 Oct 2017 08:16:34 GMT
Content-Type: text/html; charset=UTF-8
Content-Length: 0
Connection: keep-alive
Location: /
Server: TornadoServer/3.2

```

## 评论点赞/取消点赞

**Request**

比如赞 <https://www.guozaoke.com/t/30372> 的 12 楼：

```
POST /replyVote?reply_id=203544 HTTP/1.1
Host: www.guozaoke.com
Connection: keep-alive
Accept: application/json
User-Agent: Mozilla/5.0 (Linux; Android 6.0; Nexus 5 Build/MRA58N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/65.0.3325.181 Mobile Safari/537.36
Referer: https://www.guozaoke.com/t/30372
Accept-Encoding: gzip, deflate
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,zh-TW;q=0.7
Cookie: xxx

voted=1&_xsrf=xxx
```

**Response**

voted=1 的响应（点赞成功）：

```
{success: 1, message: "thanks_for_your_vote", voted: true, count: 2, changed: true}
```

voted=0 的响应（取消点赞成功）：

```
{success: 1, message: "vote_removed", voted: false, count: 1, changed: true}
```

## 关注/取消关注

关注和取消关注都是发相同的请求，请求之后都是需要重新请求个人信息页来判断是否关注和取消关注成功。

**Request**

```html
GET /f/user/youngway HTTP/1.1
Host: www.guozaoke.com
Connection: keep-alive
Upgrade-Insecure-Requests: 1
User-Agent: Mozilla/5.0 (Linux; Android 6.0; Nexus 5 Build/MRA58N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/66.0.3359.117 Mobile Safari/537.36
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8
Referer: https://www.guozaoke.com/u/youngway
Accept-Encoding: gzip, deflate
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,zh-TW;q=0.7
Cookie: _ga=GA1.2.211778315.1506434797; _xsrf=5f39918216ed46fa81444294037731d3; Hm_lvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1524528530,1524544856,1524643298,1524711283; _gid=GA1.2.2070239126.1524922970; verification="MjQ5NWYzNWQ5YTZkODA1ZmY5ZThlYzYzNTc0NjQ5MmU2OTE4ZGE0YmNhZjNiNDY3NmY4ZmQ5ZTZhZGRjMzk0OA==|1524985028|2bb9253ff306142259330ab8610db9b763694ae7"; session_id="MTYyODUxYzc4NzcwNTQ0NDFmYWQ4OWJmOGU1ZjgwNjVlNjBmZmVmMjBiYWFjMTNmOTZiOTg2YjdhYTRmZGVkZA==|1524985028|3320799a0d0b37e855c74088c3fed35e65b83a23"; user="MTE1NTQ=|1524985028|1be1826342cb95dbd6e3255145407b7bc3e48c6c"; Hm_lpvt_fc1abeddfec5c3ea88cf6cdae32cdde7=1524987630
```

**Response**

```html
HTTP/1.1 302 Found
Date: Sun, 29 Apr 2018 07:46:00 GMT
Content-Type: text/html; charset=UTF-8
Content-Length: 0
Connection: keep-alive
Location: /u/youngway
Server: TornadoServer/3.2
```

Web 上会自动跳转到个人信息页，已经关注的情况：

```html
<div class="user-page">
  <div class="profile container-box">
    <div class="ui-header">
      <a href="/u/youngway">
        <img src="http://cdn.guozaoke.com/static/avatar/52/m_default.png" alt="" class="avatar" />
      </a>
      <div class="username">youngway</div>
      <span class="label label-success" style="margin-left:4px"><a href="/f/user/youngway" style="color:#FFFFFF">取消关注</a></span>
      <div class="user-number">
        <div class="number">过早客第27152号成员</div>
        <div class="since">入住于2018-04-25</div>
      </div>
    </div>
    <div class="ui-content">
      <dl>
        <dt>ID</dt>
        <dd>youngway</dd>
      </dl>
      <dl>
        <dt>Email</dt>
        <dd>1067582***@qq.com</dd>
      </dl>
    </div>
  </div>
</div>
```

```html
<div class="user-page">
  <div class="profile container-box">
    <div class="ui-header">
      <a href="/u/youngway">
        <img src="http://cdn.guozaoke.com/static/avatar/52/m_default.png" alt="" class="avatar" />
      </a>
      <div class="username">youngway</div>
      <span class="label label-success" style="margin-left:4px"><a href="/f/user/youngway" style="color:#FFFFFF">+关注</a></span>
      <div class="user-number">
        <div class="number">过早客第27152号成员</div>
        <div class="since">入住于2018-04-25</div>
      </div>
    </div>
    <div class="ui-content">
      <dl>
        <dt>ID</dt>
        <dd>youngway</dd>
      </dl>
      <dl>
        <dt>Email</dt>
        <dd>1067582***@qq.com</dd>
      </dl>
    </div>
  </div>
</div>
```

## 消息提醒

### 判断是否有新消息提醒

这个不需要在特定的页面判断，基本所有页面都带有这个信息，实际编码的时候，选部分页面加入判断逻辑和发出通知即可。

```xml
<body>
<nav class="navbar navbar-default top-navbar">
<div class="container-fluid container">
<a href="/notifications" class="notification-indicator tooltipped downwards contextually-unread" title="mzlogin，你有4条未读提醒，去看看吧">
<span class="mail-status unread"></span>
</a>
</div>
</nav>
</body>
```

有未读消息时，a 标签才会有 `contextually-unread` 类，在 title 里有未读消息条数信息。

### 消息提醒列表

> 契约更新于 2026-12-08：每个 `<div class="notification-item">` 带有 `data-notice-kind` 属性，**类型判定以它为准**（标题文本判断仅作旧页面兼容）。当前共四种：
>
> | kind | 类型 | 说明 |
> |------|------|------|
> | 0 | 提到你 | 标题含「中提到了你」，有 `/t/` 主题链接 |
> | 1 | 回复了你的主题 | 有 `/t/` 主题链接 |
> | 3 | 收藏了你的主题 | **没有 `div.content` 节点**，解析时必须给正文置空串，否则渲染层 `setHtml(null)` 崩溃 |
> | 90 | 早点系统提醒 | 标题链接是 `/manager/points`，**不是主题**，不要当成 topic |
>
> 新版用户名拆成 `a.gzk-legacy-id`（/u/用户名）和 `a.gzk-display-name`（/u/数字ID）两个链接。

消息提醒分四种类型:

1. 别人 AT 你（kind=0）；

2. 别人回复了你的主题（kind=1）；

3. 别人收藏了你的主题（kind=3，无正文）；

4. 早点系统提醒（kind=90，无主题）。

```xml
<div class="notifications container-box">
<div class="ui-content">
<div class="notification-item">
    <a href="/u/kanqn">
        <img src="http://cdn.guozaoke.com//static/avatar/60/m_a649dc2e-cdd0-11e7-a0b7-00163e020f08.png" alt="" class="avatar">
    </a>
    <div class="main">
        <span class="title"><a href="/u/kanqn">kanqn</a> 回复了你的主题 <a href="/t/36049">一份简明的 Markdown 笔记与教程</a></span>
        <div class="content"><p>这几天在朋友圈看到推文了<br>
            嗯，学好了，又可以去装逼了。<br>
            就是这样(๑•̀ㅁ•́๑)✧</p>
        </div>
    </div>
</div>
<div class="notification-item">
    <a href="/u/jiujiujiu">
        <img src="http://cdn.guozaoke.com//static/avatar/84/m_7d822faa-51cd-11e7-a0b7-00163e020f08.png" alt="" class="avatar">
    </a>
    <div class="main">
        <span class="title"><a href="/u/jiujiujiu">jiujiujiu</a> 回复了你的主题 <a href="/t/36049">一份简明的 Markdown 笔记与教程</a></span>
        <div class="content"><p>感谢！学习！</p>
        </div>
    </div>
</div>
<div class="notification-item">
    <a href="/u/binjoo">
        <img src="http://cdn.guozaoke.com//static/avatar/13/m_51e9b48c-b8ca-11e5-a0b7-00163e020f08.png" alt="" class="avatar">
    </a>
    <div class="main">
        <span class="title"><a href="/u/binjoo">binjoo</a> 回复了你的主题 <a href="/t/36049">一份简明的 Markdown 笔记与教程</a></span>
        <div class="content"><p>用markdown有几年了，才知道后面加空格还能换行的。</p>
        </div>
    </div>
</div>
<div class="notification-item">
    <a href="/u/kanqn">
    <img src="http://cdn.guozaoke.com//static/avatar/60/m_a649dc2e-cdd0-11e7-a0b7-00163e020f08.png" alt="" class="avatar">
    </a>
    <div class="main">
        <span class="title"><a href="/u/kanqn">kanqn</a> 在 <a href="/t/35624">Visio学习视频有吗？</a> 中提到了你</span>
        <div class="content"><p><a target="_blank" href="/u/mzlogin" class="user-mention">@mzlogin</a> 那三个是下午和傍晚总共花了一个半小时画的</p>
        </div>
    </div>
</div>
```

2026-12-08 实测的新版结构（收藏类无 `div.content`，系统提醒标题链接非主题）：

```html
<!-- kind=3 收藏了你的主题：注意没有 div.content -->
<div class="notification-item" data-notice-kind="3">
  <a href="/u/zuo_2022"><img src=".../m_default.png" class="avatar"></a>
  <div class="main">
    <div class="gzk-notice-heading">
      <span class="title">
        <a href="/u/zuo_2022" class="gzk-legacy-id">zuo_2022</a>
        <a class="gzk-display-name" href="/u/72456" data-display-name="小过客">小过客</a>收藏了你的主题
        <a href="/t/134250">过早客 Android App 上新</a>
      </span>
    </div>
    <div class="gzk-notice-meta"><time class="gzk-notice-time">2026-11-05 08:32</time>...</div>
  </div>
</div>

<!-- kind=90 早点系统提醒：标题链接是 /manager/points，不是 /t/ -->
<div class="notification-item" data-notice-kind="90">
  <a href="/u/mzlogin"><img src=".../avatar.png" class="avatar"></a>
  <div class="main">
    <div class="gzk-notice-heading">
      <span class="title"><a href="/manager/points">早点系统提醒 · 查看积分管理</a></span>
    </div>
    <div class="content"><p>早点系统告警：积分账本对账发现差异...</p></div>
    <div class="gzk-notice-meta">...</div>
  </div>
</div>
```

## 屏蔽

### 已屏蔽用户列表

URL: https://www.guozaoke.com/setting/blockedUser

```html
<div class="member-lists container-box">
    <div class="ui-header">
        <span class="title">已屏蔽用户</span>
    </div>
    <div class="ui-content">
        <div class="member">
            <a href="/u/zuoluo032">
            <img src="http://cdn.guozaoke.com//static/avatar/66/m_default.png" alt="" class="avatar">
            </a>
            <span class="username">
            <a href="/u/zuoluo032">zuoluo032</a>
            </span>
        </div>
        <div class="member">
            <a href="/u/muchen">
            <img src="http://cdn.guozaoke.com//static/avatar/4/m_60714b1c-84d5-11e8-a0b7-00163e134dca.png" alt="" class="avatar">
            </a>
            <span class="username">
            <a href="/u/muchen">muchen</a>
            </span>
        </div>
    </div>
</div>
```

### 判断是否屏蔽了某用户

打开用户个人资料页

```html
<div class="col-md-3 sidebar-right mt10">
    <div class="user-page">
    <!-- some contents -->
        <div class="self-introduction container-box mt10">
            <div class="ui-content">
                <strong><a href="/u/30804/block">屏蔽此帐号</a></strong>
            </div>
        </div>

    </div>
</div>
```

> 2026-12-08 实测补充：已屏蔽时按钮文本变为「此帐号已屏蔽, 解除」，链接是 `/u/{id}/unblock`：
>
> ```html
> <div class="self-introduction container-box mt10">
>     <div class="ui-content">
>         <strong>此帐号已屏蔽, <a href="/u/30804/unblock">解除</a></strong>
>     </div>
> </div>
> ```
>
> 管理员视角会同时出现「禁用此帐号」（`/u/{id}/disable`）和「删除用户」两个额外的
> `self-introduction` 块，判定屏蔽状态时必须跳过它们。App 只实现普通用户的屏蔽/解除，
> 不实现禁用/删除。

### 屏蔽用户

**request**

```
GET /u/30804/block HTTP/1.1
Host: www.guozaoke.com
Upgrade-Insecure-Requests: 1
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_14_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/75.0.3770.100 Safari/537.36
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3
Accept-Encoding: gzip, deflate
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,zh-TW;q=0.7,fr;q=0.6,nb;q=0.5
Cookie: _ga=GA1.2.1046187808.1560091264; _xsrf=1b707684cfa94e958081aeb741c8df0a; _dx_uzZo5y=5b18d5da2f646d27d30273c14413d1af94b32512640168269d58b8bb9310e77eba7df874; verification="NDIzNzRlODJkYjJjMWY0MDFmZGIzODRmMjczMWYxZTgxMWM1OTBhMjhmMmFlNDk2ZjhlOTI3ZGZhNTA2ZWMzZA==|1561176819|237f2d37d4ee90bccde6d5ecc04f4ae12e4b07f8"; session_id="NDI3MzVkOWU0ZGU2OGVlMjc0ZTJlNTcwNTFhNDIzOTdhOTdjZjA5YWI5ODY2MWJjNTZiYTgzNzNjZGQxOWYxNA==|1561176819|fea2f0097c76cf817e6264384d87e967223ad2be"; user="MjI4Nzg=|1561176819|98fbc5bfc4b3a21385bc147aba676907012b70d4"; _dx_app_64dbb3e602c0f5a34ad58387da5aa310=5d18c775kgRMtSyRBXkBlSFmTpKZnxND7Ffev141; _gid=GA1.2.687290872.1563660719; _gat=1
```

**response**

```
HTTP/1.1 302 Found
Date: Sat, 20 Jul 2019 22:17:24 GMT
Content-Type: text/html; charset=UTF-8
Content-Length: 0
Connection: keep-alive
Location: /u/muchen
Server: TornadoServer/3.2
```

### 取消屏蔽

**request**

```
GET /u/30804/unblock HTTP/1.1
Host: www.guozaoke.com
Upgrade-Insecure-Requests: 1
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_14_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/75.0.3770.100 Safari/537.36
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3
Accept-Encoding: gzip, deflate
Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,zh-TW;q=0.7,fr;q=0.6,nb;q=0.5
Cookie: _ga=GA1.2.1046187808.1560091264; _xsrf=1b707684cfa94e958081aeb741c8df0a; _dx_uzZo5y=5b18d5da2f646d27d30273c14413d1af94b32512640168269d58b8bb9310e77eba7df874; verification="NDIzNzRlODJkYjJjMWY0MDFmZGIzODRmMjczMWYxZTgxMWM1OTBhMjhmMmFlNDk2ZjhlOTI3ZGZhNTA2ZWMzZA==|1561176819|237f2d37d4ee90bccde6d5ecc04f4ae12e4b07f8"; session_id="NDI3MzVkOWU0ZGU2OGVlMjc0ZTJlNTcwNTFhNDIzOTdhOTdjZjA5YWI5ODY2MWJjNTZiYTgzNzNjZGQxOWYxNA==|1561176819|fea2f0097c76cf817e6264384d87e967223ad2be"; user="MjI4Nzg=|1561176819|98fbc5bfc4b3a21385bc147aba676907012b70d4"; _dx_app_64dbb3e602c0f5a34ad58387da5aa310=5d18c775kgRMtSyRBXkBlSFmTpKZnxND7Ffev141; _gid=GA1.2.687290872.1563660719
```

**response**

```
HTTP/1.1 302 Found
Date: Sat, 20 Jul 2019 22:20:14 GMT
Content-Type: text/html; charset=UTF-8
Content-Length: 0
Connection: keep-alive
Location: /u/muchen
Server: TornadoServer/3.2
```
