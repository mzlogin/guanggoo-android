package org.mazhuang.guanggoo.data.task;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.UserProfile;


/**
 *
 * @author Lenovo
 * @date 2017/9/29
 */

public class GetUserProfileTask extends BaseTask<UserProfile> {
    private String mUrl;

    public GetUserProfileTask(String url, OnResponseListener<UserProfile> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        Document doc;

        try {
            doc = get(mUrl);
        } catch (Exception e) {
            e.printStackTrace();
            failedOnUI(errorMessage(e, "操作失败，请稍后重试"));
            return;
        }

        UserProfile profile = parseProfile(doc, mUrl);
        if (profile == null || !profile.isValid()) {
            failedOnUI("获取用户资料出错");
            return;
        }

        successOnUI(profile);
    }

    /**
     * 解析用户资料页。抽成静态方法便于用本地 HTML fixture 单测。
     * 兼容 2017 年旧结构（.number/.since）与 2026 年新结构（div.user-number 下的 span + time）。
     */
    public static UserProfile parseProfile(Document doc, String url) {
        if (doc == null) {
            return null;
        }

        Elements userProfileElements = doc.select("div.user-page .profile");
        if (userProfileElements.isEmpty()) {
            return null;
        }

        Elements headerElements = userProfileElements.select("div.ui-header");
        if (headerElements.isEmpty()) {
            return null;
        }
        Element header = headerElements.first();

        UserProfile profile = new UserProfile();
        profile.setUrl(url);

        profile.setAvatar(header.select("img.avatar").attr("src"));
        profile.setUsername(header.select("div.username").text());

        parseUserNumber(header, profile);
        parseSignature(header, profile);
        parseFollowStatus(header, profile);
        parseBlockStatus(doc, profile);
        parseListAccessibility(doc, profile);

        return profile;
    }

    /**
     * 用户页右侧 usercard 的主题/回复/收藏数字：
     * - 可访问：<strong><a href="/u/xxx/topics">12</a></strong>
     * - 不可访问：<strong><span class="text-muted" title="主题列表未公开">3</span></strong>
     * 也就是「数字能点就能进，不能点就别让用户进」。在用户详情页提前判断，
     * 无需等点进去收到 403 再报错。
     */
    private static void parseListAccessibility(Document doc, UserProfile profile) {
        Element userCard = doc.select("div.usercard").first();
        if (userCard == null) {
            // 旧版页面 / 页面改版：没有统计卡片时保持入口可用，避免误伤
            return;
        }
        profile.setTopicsAccessible(isStatusAccessible(userCard, "status-topic"));
        profile.setRepliesAccessible(isStatusAccessible(userCard, "status-reply"));
        profile.setFavoritesAccessible(isStatusAccessible(userCard, "status-favorite"));
    }

    private static boolean isStatusAccessible(Element userCard, String statusClass) {
        Element status = userCard.select("div." + statusClass).first();
        if (status == null) {
            return true;
        }
        Element strong = status.select("strong").first();
        if (strong == null) {
            return true;
        }
        Element link = strong.select("a[href]").first();
        return link != null && !link.attr("href").trim().isEmpty();
    }

    /**
     * 个人签名。新版用户页在 header 内有 <p class="gzk-card-signature" title="...">签名文本</p>。
     * 部分用户没有签名字段（节点不存在），此时留空即可，不影响 isValid()。
     */
    private static void parseSignature(Element header, UserProfile profile) {
        Element signature = header.select("p.gzk-card-signature").first();
        if (signature == null) {
            return;
        }
        String text = signature.text().trim();
        if (text.isEmpty()) {
            // 有些页面文本被样式隐藏，title 属性仍保留完整签名
            text = signature.attr("title").trim();
        }
        if (!text.isEmpty()) {
            profile.setSignature(text);
        }
    }

    /**
     * 编号与加入时间。
     * 旧：<div class="number">过早客第11554号成员</div><div class="since">入住于2016-11-11</div>
     * 新：<div class="user-number"><span>第11554号成员</span><span>...<time datetime="2016-11-11">2016-11-11</time>加入</span></div>
     */
    private static void parseUserNumber(Element header, UserProfile profile) {
        Element numberBlock = header.select("div.user-number").first();
        if (numberBlock == null) {
            return;
        }

        // 新结构：user-number 下直接是 span
        Elements spans = numberBlock.select("span");
        if (!spans.isEmpty()) {
            String number = spans.first().text().trim();
            if (!number.isEmpty()) {
                profile.setNumber(number);
            }
            // 加入时间优先取 time 标签的文本，其次用 datetime 属性
            Element time = numberBlock.select("time").first();
            if (time != null) {
                String since = time.text().trim();
                if (since.isEmpty()) {
                    since = time.attr("datetime").trim();
                }
                profile.setSince(since);
            } else {
                for (Element span : spans) {
                    String text = span.text().trim();
                    if (text.contains("加入") || text.contains("入住")) {
                        profile.setSince(text);
                        break;
                    }
                }
            }
            return;
        }

        // 旧结构：.number / .since
        Element number = numberBlock.select(".number").first();
        if (number != null) {
            profile.setNumber(number.text().trim());
        }
        Element since = numberBlock.select(".since").first();
        if (since != null) {
            profile.setSince(since.text().trim());
        }
    }

    /**
     * 关注状态。
     * 旧：span.label-success 里的 a 文本为「取消关注」表示已关注。
     * 新：span.gzk-profile-follow 里的 a 文本为「+关注」(未关注) / 「取消关注」(已关注)。
     * 注意新的「在线」标签也带 label-success，不能再用它判断关注。
     */
    private static void parseFollowStatus(Element header, UserProfile profile) {
        Element follow = header.select("span.gzk-profile-follow").first();
        if (follow == null) {
            // 兼容旧结构，但排除「在线」等非关注标签
            follow = header.select("span.label-success").first();
        }
        if (follow == null) {
            return;
        }
        String text = follow.select("a").text().trim();
        profile.setFollowed("取消关注".equals(text));
    }

    /**
     * 屏蔽状态。正面识别两种控件，而不是「找不到屏蔽按钮就算已屏蔽」的反向推断：
     * - 未屏蔽：<strong><a href="/u/{id}/block">屏蔽此帐号</a></strong>
     * - 已屏蔽：<strong>此帐号已屏蔽, <a href="/u/{id}/unblock">解除</a></strong>
     *
     * 管理员视角会同时出现「禁用此帐号」「删除用户」两个块，它们与屏蔽状态无关，
     * 必须跳过；普通用户视角只有上述屏蔽控件其一。两者都能正确判定。
     */
    private static void parseBlockStatus(Document doc, UserProfile profile) {
        Elements blocks = doc.select("div.sidebar-right .user-page .self-introduction .ui-content");
        for (Element element : blocks) {
            String text = element.text().trim();
            // 已屏蔽：文本含「已屏蔽」，或存在 /unblock 链接（用结尾匹配，避免与 /block 混淆）
            if (text.contains("已屏蔽") || !element.select("a[href$=/unblock]").isEmpty()) {
                profile.setBlocked(true);
                return;
            }
            // 未屏蔽：a 文本为「屏蔽此帐号」，或存在 /block 链接
            String linkText = element.select("a").text().trim();
            if ("屏蔽此帐号".equals(linkText) || !element.select("a[href$=/block]").isEmpty()) {
                profile.setBlocked(false);
                return;
            }
            // 其余块（管理员的禁用/删除）跳过，继续找屏蔽控件
        }
        // 没有屏蔽控件（未登录/页面改版/看自己）：保持默认未屏蔽，
        // 避免误判为已屏蔽而显示「取消屏蔽」。
    }
}
