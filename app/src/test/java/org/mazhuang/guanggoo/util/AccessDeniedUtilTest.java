package org.mazhuang.guanggoo.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.jsoup.Jsoup;
import org.junit.Test;

/**
 * 用户列表访问权限提示提取的回归测试。
 * fixture 来自 2026-12-09 对 /u/78362/topics、/u/78362/replies 的 403 响应实测。
 */
public class AccessDeniedUtilTest {

    private static final String TOPICS_403 =
            "<html><body>"
                    + "<div class='container-box'>"
                    + "<div class='ui-header'>fluffy 的主题列表</div>"
                    + "<div class='ui-content'>"
                    + "<p class='text-muted' style='margin:12px 0'>该用户已设置主题列表的访问权限。</p>"
                    + "<a href='/u/78362'>返回个人主页</a>"
                    + "</div></div></body></html>";

    private static final String REPLIES_403 =
            "<html><body>"
                    + "<div class='container-box'>"
                    + "<div class='ui-header'>fluffy 的回复列表</div>"
                    + "<div class='ui-content'>"
                    + "<p class='text-muted' style='margin:12px 0'>该用户已设置回复列表的访问权限。</p>"
                    + "<a href='/u/78362'>返回个人主页</a>"
                    + "</div></div></body></html>";

    @Test
    public void extractTopicsAccessDeniedMessage() {
        assertEquals("该用户已设置主题列表的访问权限。",
                AccessDeniedUtil.extractMessage(Jsoup.parse(TOPICS_403)));
    }

    @Test
    public void extractRepliesAccessDeniedMessage() {
        assertEquals("该用户已设置回复列表的访问权限。",
                AccessDeniedUtil.extractMessage(Jsoup.parse(REPLIES_403)));
    }

    @Test
    public void normalListPageReturnsNull() {
        // 正常列表页没有权限提示，不应误判
        String normal = "<html><body><div class='topic-item'><h3 class='title'>正常主题</h3></div></body></html>";
        assertNull(AccessDeniedUtil.extractMessage(Jsoup.parse(normal)));
    }

    @Test
    public void fallbackToPatternWhenClassMissing() {
        // 网站微调了 class，但文案还在正文里，正则兜底仍能提取
        String html = "<html><body><div class='ui-content'>该用户已设置主题列表的访问权限。</div></body></html>";
        assertEquals("该用户已设置主题列表的访问权限。",
                AccessDeniedUtil.extractMessage(Jsoup.parse(html)));
    }

    @Test
    public void failureMessageUsesHintOrFallback() {
        assertEquals("该用户已设置主题列表的访问权限。",
                AccessDeniedUtil.failureMessage(Jsoup.parse(TOPICS_403), "获取主题列表失败"));
        assertEquals("获取主题列表失败",
                AccessDeniedUtil.failureMessage(Jsoup.parse("<html><body></body></html>"), "获取主题列表失败"));
    }

    @Test
    public void nullDocumentReturnsNull() {
        assertNull(AccessDeniedUtil.extractMessage(null));
    }
}
