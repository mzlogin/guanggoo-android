package org.mazhuang.guanggoo.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;
import org.mazhuang.guanggoo.data.entity.SearchResult;
import org.mazhuang.guanggoo.data.entity.SearchResultPage;

/**
 * 搜索结果与 2026-12-09 网站结构同步后的回归测试，仅使用本地 HTML fixture。
 */
public class SearchResultSyncTest {

    private static final String BASE_URL = "https://www.guozaoke.com/search?q=android&scope=all";

    /** 2026-12-09 线上真实结构：h3 + gzk-result-* + gzk-sr-pill，分页文案「下一页 ›」 */
    private static final String NEW_PAGE =
            "<html><body><section class='search'>"
                    + "<article class='result'>"
                    + "<div class='gzk-result-head'>"
                    + "<h3><a href='/t/3918?p=1'>Android开发工程师极速养成计划</a></h3>"
                    + "<span class='gzk-sr-pill'>主题正文</span></div>"
                    + "<p class='excerpt'><mark>Android</mark>开发工程师养成计划</p>"
                    + "<div class='meta'>"
                    + "<a class='gzk-result-node' href='/node/IT'>IT技术</a>"
                    + "<span class='gzk-sr-dot'>·</span>"
                    + "<a class='gzk-result-author' href='/u/P2P'>P2P</a>"
                    + "<span class='gzk-sr-dot'>·</span>"
                    + "<time>2015-05-05 15:47:09</time></div></article>"
                    + "<article class='result'>"
                    + "<div class='gzk-result-head'>"
                    + "<h3><a href='/search/reply/1211'>搬个凳子,准备看google IO 2014 直播</a></h3>"
                    + "<span class='gzk-sr-pill'>回复命中</span></div>"
                    + "<p class='excerpt'><mark>Android</mark> L / <mark>Android</mark> wear</p>"
                    + "<div class='meta'>"
                    + "<a class='gzk-result-node' href='/node/digital'>硬件数码</a>"
                    + "<span class='gzk-sr-dot'>·</span>"
                    + "<a class='gzk-result-author' href='/u/smartisan'>smartisan</a>"
                    + "<span class='gzk-sr-dot'>·</span>"
                    + "<time>2014-06-25 20:01:57</time></div></article>"
                    + "<nav class='search-pages'>"
                    + "<span class='gzk-page-num'>第 1 页</span>"
                    + "<span><a href='/search?q=android&amp;scope=all&amp;p=2'>下一页 ›</a></span>"
                    + "</nav></section></body></html>";

    /** 旧结构：h2 + meta 内的纯文本用「·」分隔 */
    private static final String OLD_PAGE =
            "<html><body>"
                    + "<article class='result'><h2><a href='/t/1'>旧版标题</a></h2>"
                    + "<div class='meta'><a href='/node/IT'>IT技术</a><a href='/u/foo'>foo</a>"
                    + "2017-01-01 · 主题正文</div></article>"
                    + "<nav class='search-pages'><a href='/search?q=x&amp;p=2'>下一页</a></nav>"
                    + "</body></html>";

    private static Document parse(String html) {
        return Jsoup.parse(html, BASE_URL);
    }

    @Test
    public void parseNewResults() {
        SearchResultPage page = GetSearchResultTask.parsePage(parse(NEW_PAGE));

        assertEquals(2, page.getData().size());
        SearchResult first = page.getData().get(0);
        assertEquals("Android开发工程师极速养成计划", first.getTitle());
        assertEquals("https://www.guozaoke.com/t/3918?p=1", first.getUrl());
        assertEquals("IT技术", first.getNodeTitle());
        assertEquals("P2P", first.getAuthor());
        assertEquals("2015-05-05 15:47:09", first.getDate());
        assertEquals("主题正文", first.getHitType());
        assertTrue(first.getExcerptHtml().contains("<mark>"));
    }

    @Test
    public void replyHitKeepsSearchReplyUrl() {
        SearchResultPage page = GetSearchResultTask.parsePage(parse(NEW_PAGE));
        SearchResult second = page.getData().get(1);

        assertEquals("https://www.guozaoke.com/search/reply/1211", second.getUrl());
        assertEquals("回复命中", second.getHitType());
        assertEquals("smartisan", second.getAuthor());
    }

    @Test
    public void parseNextPageWithArrowSuffix() {
        SearchResultPage page = GetSearchResultTask.parsePage(parse(NEW_PAGE));
        assertEquals("https://www.guozaoke.com/search?q=android&scope=all&p=2",
                page.getNextPageUrl());
    }

    @Test
    public void parseOldStructureStillWorks() {
        SearchResultPage page = GetSearchResultTask.parsePage(parse(OLD_PAGE));

        assertEquals(1, page.getData().size());
        SearchResult result = page.getData().get(0);
        assertEquals("旧版标题", result.getTitle());
        assertEquals("https://www.guozaoke.com/t/1", result.getUrl());
        assertEquals("IT技术", result.getNodeTitle());
        assertEquals("foo", result.getAuthor());
        assertEquals("2017-01-01", result.getDate());
        assertEquals("主题正文", result.getHitType());
        assertEquals("https://www.guozaoke.com/search?q=x&p=2", page.getNextPageUrl());
    }

    @Test
    public void articlesWithoutTitleLinkAreSkipped() {
        String html = "<article class='result'><div class='gzk-result-head'>"
                + "<span>没有链接的结果</span></div></article>";
        SearchResultPage page = GetSearchResultTask.parsePage(parse(html));

        assertTrue(page.getData().isEmpty());
        assertNull(page.getNextPageUrl());
    }

    @Test
    public void titleLinkWithoutHrefIsSkipped() {
        String html = "<article class='result'><h3><a>标题</a></h3></article>";
        SearchResultPage page = GetSearchResultTask.parsePage(parse(html));

        assertTrue(page.getData().isEmpty());
    }

    @Test
    public void noNextPageLink() {
        String html = "<article class='result'><h3><a href='/t/2'>标题</a></h3></article>"
                + "<nav class='search-pages'><span class='gzk-page-num'>第 1 页</span></nav>";
        SearchResultPage page = GetSearchResultTask.parsePage(parse(html));

        assertEquals(1, page.getData().size());
        assertNull(page.getNextPageUrl());
    }

    @Test
    public void relativeNextPageUrlFallback() {
        // 不设 baseUri 时 absUrl 为空，仍要能从 href 属性拿到相对地址
        Document doc = Jsoup.parse(NEW_PAGE);
        SearchResultPage page = GetSearchResultTask.parsePage(doc);

        assertNotNull(page.getNextPageUrl());
        assertFalse(page.getData().isEmpty());
        assertTrue(page.getNextPageUrl().contains("p=2"));
    }

    @Test
    public void nullDocumentReturnsEmptyPage() {
        SearchResultPage page = GetSearchResultTask.parsePage(null);

        assertNotNull(page);
        assertTrue(page.getData().isEmpty());
        assertNull(page.getNextPageUrl());
    }
}
