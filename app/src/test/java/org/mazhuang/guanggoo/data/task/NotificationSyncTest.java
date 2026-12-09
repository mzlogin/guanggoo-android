package org.mazhuang.guanggoo.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.Test;
import org.mazhuang.guanggoo.data.entity.Notification;

/**
 * 消息提醒功能与网站契约同步后的回归测试。
 * 使用本地 HTML fixture（还原 2026-12-08 实测的四种 data-notice-kind），不访问网络。
 * 注意：真实链路中 BaseTask.fixLink() 会把相对链接改写成绝对 URL，
 * 因此这里用带 baseUri 的解析 + 模拟 fixLink，确保覆盖真机上的 URL 形态。
 */
public class NotificationSyncTest {

    private static final String BASE = "https://www.guozaoke.com";

    /** 模拟 BaseTask.fixLink()：把相对 href/src 改写成绝对 URL。 */
    private static void fixLinks(Document doc) {
        for (Element link : doc.select("[href]")) {
            String href = link.attr("href");
            if (!href.toLowerCase().startsWith("http")) {
                link.attr("href", link.absUrl("href"));
            }
        }
        for (Element link : doc.select("[src]")) {
            String src = link.attr("src");
            if (!src.toLowerCase().startsWith("http")) {
                link.attr("src", link.absUrl("src"));
            }
        }
    }

    private static Notification parse(String kind, String titleHtml, String contentHtml) {
        String html = "<div class=\"notification-item\" data-notice-kind=\"" + kind + "\">"
                + "<a href=\"/u/testuser\"><img class=\"avatar\" src=\"a.png\"></a>"
                + "<div class=\"main\"><div class=\"gzk-notice-heading\"><span class=\"title\">"
                + titleHtml + "</span></div>" + contentHtml + "</div></div>";
        Document doc = Jsoup.parse(html, BASE);
        fixLinks(doc);
        return GetNotificationListTask.createNotificationFromElement(doc.selectFirst("div.notification-item"));
    }

    @Test
    public void parseMentionedByKind() {
        Notification n = parse("0",
                "<a href='/u/zpq1990'>zpq1990</a> 在 <a href='/t/126120'>某主题</a> 中提到了你",
                "<div class='content'><p>@你 内容</p></div>");
        assertEquals(Notification.TYPE_MENTIONED, n.getType());
        assertEquals("某主题", n.getTitle());
        assertTrue(n.getTitleUrl().endsWith("/t/126120"));
        assertNotNull(n.getTopic());
        assertTrue(n.getContent().contains("@你"));
    }

    @Test
    public void parseReplyByKindWithAbsoluteUrl() {
        // 真机场景：fixLink 后 href 是绝对 URL，必须仍能识别出帖子链接
        Notification n = parse("1",
                "<a href='/u/isaucycy'>isaucycy</a> 回复了你的主题 <a href='/t/134250'>Android App</a>",
                "<div class='content'><p>回复内容</p></div>");
        assertEquals(Notification.TYPE_REPLY, n.getType());
        assertEquals("Android App", n.getTitle());
        assertEquals(BASE + "/t/134250", n.getTitleUrl());
        assertNotNull(n.getTopic());
    }

    @Test
    public void favoriteWithoutContentHasEmptyContent() {
        // 网站真实结构：kind=3「收藏了你的主题」没有 div.content，content 必须是空串，
        // 且标题应是帖子标题、跳转应指向帖子（而不是用户页）。
        Notification n = parse("3",
                "<a href='/u/zuo_2022'>zuo_2022</a>收藏了你的主题 <a href='/t/134250'>Android App</a>",
                "");
        assertEquals(Notification.TYPE_FAVORITED, n.getType());
        assertEquals("", n.getContent());
        assertEquals("Android App", n.getTitle());
        assertEquals(BASE + "/t/134250", n.getTitleUrl());
        assertNotNull(n.getTopic());
    }

    @Test
    public void systemNoticeHasNoTopicAndNoJump() {
        // kind=90 的标题链接是 /manager/points，不是主题；系统提醒不做跳转。
        Notification n = parse("90",
                "<a href='/manager/points'>早点系统提醒 · 查看积分管理</a>",
                "<div class='content'><p>积分账本对账发现差异</p></div>");
        assertEquals(Notification.TYPE_SYSTEM, n.getType());
        assertNull(n.getTopic());
        assertTrue(n.getTitle().contains("系统提醒"));
        assertNull(n.getTitleUrl());
    }

    @Test
    public void fallbackToTitleWhenKindMissing() {
        // 旧版页面没有 data-notice-kind，靠标题文本判断。
        String html = "<div class='notification-item'>"
                + "<span class='title'><a href='/u/x'>x</a>收藏了你的主题 <a href='/t/1'>T</a></span>"
                + "</div>";
        Document doc = Jsoup.parse(html, BASE);
        fixLinks(doc);
        Notification n = GetNotificationListTask.createNotificationFromElement(
                doc.selectFirst("div.notification-item"));
        assertEquals(Notification.TYPE_FAVORITED, n.getType());
        assertEquals("", n.getContent());
        assertEquals(BASE + "/t/1", n.getTitleUrl());
    }

    @Test
    public void topicLinkRegexRejectsUserAndManagerLinks() {
        // /u/ 和 /manager/ 都不能被当成主题链接
        Notification n = parse("0",
                "<a href='/u/zpq1990'>zpq1990</a> 在 <a href='/manager/points'>后台</a> 中提到了你",
                "");
        assertNull(n.getTopic());
        assertNull(n.getTitleUrl());
    }

    @Test
    public void parseNoticeTime() {
        Notification n = parse("1",
                "<a href='/u/x'>x</a> 回复了你的主题 <a href='/t/1'>T</a>",
                "<div class='content'>ok</div>"
                        + "<div class='gzk-notice-meta'>"
                        + "<time class='muted gzk-notice-time'>2026-12-08 00:00</time></div>");
        assertEquals("2026-12-08 00:00", n.getTime());
    }

    @Test
    public void parseNoticeTimeFallbackToPlainTimeTag() {
        // 旧结构可能没有 gzk-notice-time 类，用普通 time 标签兜底
        Notification n = parse("1",
                "<a href='/u/x'>x</a> 回复了你的主题 <a href='/t/1'>T</a>",
                "<time>2025-11-23 21:47</time>");
        assertEquals("2025-11-23 21:47", n.getTime());
    }

    @Test
    public void missingTimeIsNull() {
        Notification n = parse("3",
                "<a href='/u/x'>x</a>收藏了你的主题 <a href='/t/1'>T</a>", "");
        assertNull(n.getTime());
    }

    @Test
    public void parseKindDirectly() {
        assertEquals(Notification.TYPE_MENTIONED, GetNotificationListTask.parseNoticeKind("0", ""));
        assertEquals(Notification.TYPE_REPLY, GetNotificationListTask.parseNoticeKind("1", ""));
        assertEquals(Notification.TYPE_FAVORITED, GetNotificationListTask.parseNoticeKind("3", ""));
        assertEquals(Notification.TYPE_SYSTEM, GetNotificationListTask.parseNoticeKind("90", ""));
        assertEquals(Notification.TYPE_REPLY, GetNotificationListTask.parseNoticeKind("", "未知标题"));
    }
}
