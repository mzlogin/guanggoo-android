package org.mazhuang.guanggoo.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;
import org.mazhuang.guanggoo.data.entity.UserProfile;

/**
 * 用户详情功能与网站契约同步后的回归测试。
 * 使用本地 HTML fixture（新结构来自 2026-12-08 实测，旧结构来自历史文档），不访问网络。
 */
public class UserProfileSyncTest {

    /** 2026-12-08 实测的新版用户页结构 */
    private static final String NEW_PROFILE =
            "<div class='user-page'><div class='profile container-box'>"
                    + "<div class='ui-header'>"
                    + "<a class='gzk-profile-avatar' href='/u/zpq1990'>"
                    + "<img src='https://static.guozaoke.com/static/avatar/37/m_default.png' class='avatar'></a>"
                    + "<div class='gzk-profile-main'><div class='gzk-profile-identity'>"
                    + "<div class='username gzk-legacy-id'>zpq1990</div>"
                    + "<div class='gzk-card-display'><a class='gzk-display-name'>zpq1990</a></div>"
                    + "<span class='label label-success gzk-online'>在线</span>"
                    + "</div>"
                    + "<p class='gzk-card-signature' title='面朝大海，春暖花开'>面朝大海，春暖花开</p>"
                    + "<div class='user-number'>"
                    + "<span>第23037号成员</span>"
                    + "<span><span class='member-separator'>·</span>"
                    + "<time datetime='2017-10-18'>2017-10-18</time>加入</span>"
                    + "</div>"
                    + "<div class='gzk-profile-actions'>"
                    + "<span class='label gzk-profile-follow gzk-profile-action'>"
                    + "<a href='/f/user/zpq1990'>+关注</a></span>"
                    + "</div></div></div></div></div>";

    /** 2017 年历史文档里的旧版结构 */
    private static final String OLD_PROFILE =
            "<div class='user-page'><div class='profile container-box'><div class='ui-header'>"
                    + "<a href='/u/mzlogin'><img src='http://cdn.guozaoke.com/a.png' class='avatar'></a>"
                    + "<div class='username'>mzlogin</div>"
                    + "<div class='user-number'>"
                    + "<div class='number'>过早客第11554号成员</div>"
                    + "<div class='since'>入住于2016-11-11</div>"
                    + "</div></div></div></div>";

    private static String withStats(String topic, String reply, String favorite) {
        return NEW_PROFILE
                + "<div class='sidebar-right'><div class='usercard container-box'><div class='ui-content'>"
                + "<div class='status status-topic'><strong>" + topic + "</strong> 主题</div>"
                + "<div class='status status-reply'><strong>" + reply + "</strong> 回复</div>"
                + "<div class='status status-favorite'><strong>" + favorite + "</strong> 收藏</div>"
                + "<div class='status status-reputation'><strong>244</strong> 信用</div>"
                + "</div></div></div>";
    }

    private static final String LINK =
            "<a href='https://www.guozaoke.com/u/zpq1990/topics'>3</a>";
    private static final String HIDDEN =
            "<span class='text-muted' title='列表未公开'>3</span>";

    @Test
    public void parseNewProfileStructure() {
        Document doc = Jsoup.parse(NEW_PROFILE);
        UserProfile profile = GetUserProfileTask.parseProfile(doc, "https://www.guozaoke.com/u/zpq1990");

        assertNotNull(profile);
        assertEquals("zpq1990", profile.getUsername());
        assertTrue(profile.getAvatar().contains("m_default.png"));
        assertEquals("第23037号成员", profile.getNumber());
        assertEquals("2017-10-18", profile.getSince());
        assertEquals("面朝大海，春暖花开", profile.getSignature());
        assertTrue(profile.isValid());
    }

    @Test
    public void parseOldProfileStructure() {
        Document doc = Jsoup.parse(OLD_PROFILE);
        UserProfile profile = GetUserProfileTask.parseProfile(doc, "https://www.guozaoke.com/u/mzlogin");

        assertNotNull(profile);
        assertEquals("mzlogin", profile.getUsername());
        assertEquals("过早客第11554号成员", profile.getNumber());
        assertEquals("入住于2016-11-11", profile.getSince());
        assertTrue(profile.isValid());
    }

    @Test
    public void onlineLabelIsNotMistakenForFollowed() {
        // 新结构里「在线」也带 label-success，不能据此判为已关注
        Document doc = Jsoup.parse(NEW_PROFILE);
        UserProfile profile = GetUserProfileTask.parseProfile(doc, "https://www.guozaoke.com/u/zpq1990");
        assertFalse(profile.isFollowed());
    }

    @Test
    public void followedStateWhenButtonSaysCancel() {
        String html = NEW_PROFILE.replace("+关注", "取消关注");
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(html), "https://www.guozaoke.com/u/zpq1990");
        assertTrue(profile.isFollowed());
    }

    @Test
    public void missingProfileReturnsNull() {
        assertNull(GetUserProfileTask.parseProfile(Jsoup.parse("<html><body><div class='login'></div></body></html>"), "url"));
        assertNull(GetUserProfileTask.parseProfile(null, "url"));
    }

    @Test
    public void signatureFallsBackToTitleAttribute() {
        // 文本被样式隐藏时，title 属性保留完整签名
        String html = NEW_PROFILE.replace(">面朝大海，春暖花开</p>", "></p>");
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(html), "url");
        assertNotNull(profile);
        assertEquals("面朝大海，春暖花开", profile.getSignature());
    }

    @Test
    public void signatureAbsentIsNull() {
        // 部分用户没有签名节点，解析结果应为 null 且不影响 isValid
        String html = NEW_PROFILE.replace("<p class='gzk-card-signature' title='面朝大海，春暖花开'>面朝大海，春暖花开</p>", "");
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(html), "url");
        assertNotNull(profile);
        assertNull(profile.getSignature());
        assertTrue(profile.isValid());
    }

    @Test
    public void oldStructureHasNoSignature() {
        // 2017 年旧版页面没有 gzk-card-signature，不报错
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(OLD_PROFILE), "url");
        assertNotNull(profile);
        assertNull(profile.getSignature());
        assertTrue(profile.isValid());
    }

    /** 构造：header（来自 NEW_PROFILE）+ 右侧栏的屏蔽控件 */
    private static Document withBlockControls(String blockControls) {
        String html = NEW_PROFILE
                + "<div class='sidebar-right'><div class='user-page'>" + blockControls + "</div></div>";
        return Jsoup.parse(html);
    }

    @Test
    public void normalUserViewingUnblocked() {
        // 普通用户视角：只有「屏蔽此帐号」
        String controls = "<div class='self-introduction'><div class='ui-content'>"
                + "<strong><a href='/u/23037/block'>屏蔽此帐号</a></strong></div></div>";
        assertFalse(GetUserProfileTask.parseProfile(withBlockControls(controls), "url").isBlocked());
    }

    @Test
    public void normalUserViewingBlocked() {
        // 普通用户视角：已屏蔽时是「此帐号已屏蔽, 解除」
        String controls = "<div class='self-introduction'><div class='ui-content'>"
                + "<strong>此帐号已屏蔽, <a href='/u/23037/unblock'>解除</a></strong></div></div>";
        assertTrue(GetUserProfileTask.parseProfile(withBlockControls(controls), "url").isBlocked());
    }

    @Test
    public void adminViewingUnblocked() {
        // 管理员视角：额外有禁用/删除，但屏蔽判定不受影响
        String controls = "<div class='self-introduction'><div class='ui-content'>"
                + "<strong><a href='/u/23037/disable'>禁用此帐号</a></strong></div></div>"
                + "<div class='self-introduction'><div class='ui-content'>"
                + "<button>删除用户</button></div></div>"
                + "<div class='self-introduction'><div class='ui-content'>"
                + "<strong><a href='/u/23037/block'>屏蔽此帐号</a></strong></div></div>";
        assertFalse(GetUserProfileTask.parseProfile(withBlockControls(controls), "url").isBlocked());
    }

    @Test
    public void adminViewingBlocked() {
        // 管理员视角：已屏蔽用户，禁用/删除在前，屏蔽控件在后
        String controls = "<div class='self-introduction'><div class='ui-content'>"
                + "<strong><a href='/u/23037/disable'>禁用此帐号</a></strong></div></div>"
                + "<div class='self-introduction'><div class='ui-content'>"
                + "<button>删除用户</button></div></div>"
                + "<div class='self-introduction'><div class='ui-content'>"
                + "<strong>此帐号已屏蔽, <a href='/u/23037/unblock'>解除</a></strong></div></div>";
        assertTrue(GetUserProfileTask.parseProfile(withBlockControls(controls), "url").isBlocked());
    }

    @Test
    public void noBlockControlDefaultsToUnblocked() {
        // 未登录 / 页面改版 / 看自己：没有屏蔽控件，默认未屏蔽，不误判
        UserProfile profile = GetUserProfileTask.parseProfile(withBlockControls(""), "url");
        assertNotNull(profile);
        assertFalse(profile.isBlocked());
    }

    @Test
    public void clickableCountsMeanAccessible() {
        // 2026-12-09 实测：普通用户三个数字都是链接，fixLink 后为绝对 URL
        UserProfile profile = GetUserProfileTask.parseProfile(
                Jsoup.parse(withStats(LINK, LINK, LINK)), "url");
        assertNotNull(profile);
        assertTrue(profile.isTopicsAccessible());
        assertTrue(profile.isRepliesAccessible());
        assertTrue(profile.isFavoritesAccessible());
    }

    @Test
    public void mutedCountsMeanNotAccessible() {
        // 访问权限关闭时数字是 span.text-muted，不是链接
        UserProfile profile = GetUserProfileTask.parseProfile(
                Jsoup.parse(withStats(HIDDEN, HIDDEN, HIDDEN)), "url");
        assertNotNull(profile);
        assertFalse(profile.isTopicsAccessible());
        assertFalse(profile.isRepliesAccessible());
        assertFalse(profile.isFavoritesAccessible());
    }

    @Test
    public void accessibilityIsParsedPerList() {
        UserProfile profile = GetUserProfileTask.parseProfile(
                Jsoup.parse(withStats(LINK, HIDDEN, LINK)), "url");
        assertTrue(profile.isTopicsAccessible());
        assertFalse(profile.isRepliesAccessible());
        assertTrue(profile.isFavoritesAccessible());
    }

    @Test
    public void missingStatsCardKeepsEntriesAccessible() {
        // 旧版页面没有 usercard：没有反证时不要禁用入口
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(NEW_PROFILE), "url");
        assertTrue(profile.isTopicsAccessible());
        assertTrue(profile.isRepliesAccessible());
        assertTrue(profile.isFavoritesAccessible());
    }

    @Test
    public void invalidWhenNumberAndSinceMissing() {
        // 这正是失效时的表现：.number/.since 被删掉后 isValid() 为 false
        String html = "<div class='user-page'><div class='profile'><div class='ui-header'>"
                + "<img src='a.png' class='avatar'><div class='username'>x</div>"
                + "<div class='user-number'></div></div></div></div>";
        UserProfile profile = GetUserProfileTask.parseProfile(Jsoup.parse(html), "url");
        assertNotNull(profile);
        assertFalse(profile.isValid());
    }
}
