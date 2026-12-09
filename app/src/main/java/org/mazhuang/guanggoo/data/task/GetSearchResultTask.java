package org.mazhuang.guanggoo.data.task;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.SearchResult;
import org.mazhuang.guanggoo.data.entity.SearchResultPage;

import java.util.ArrayList;
import java.util.List;

/**
 * 获取帖子搜索结果。
 *
 * @author mazhuang
 */
public class GetSearchResultTask extends BaseTask<SearchResultPage> {

    private static final String NEXT_PAGE_TEXT = "下一页";

    private final String mUrl;

    public GetSearchResultTask(String url, OnResponseListener<SearchResultPage> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        try {
            Document doc = get(mUrl);
            successOnUI(parsePage(doc));
        } catch (Exception e) {
            e.printStackTrace();
            failedOnUI("搜索失败，请稍后重试");
        }
    }

    /** 抽成静态纯 Java 方法，便于用本地 HTML fixture 回归测试。 */
    public static SearchResultPage parsePage(Document doc) {
        SearchResultPage page = new SearchResultPage();
        if (doc == null) {
            return page;
        }

        for (Element article : doc.select("article.result")) {
            SearchResult result = parseArticle(article);
            if (result != null) {
                page.getData().add(result);
            }
        }
        page.setNextPageUrl(parseNextPageUrl(doc));
        return page;
    }

    /**
     * 当前网站分页文案是「下一页 ›」，旧版是「下一页」。
     * fixLink() 会把 href 改成绝对 URL；fixture 里可能是相对 URL，都要兼容。
     */
    private static String parseNextPageUrl(Document doc) {
        for (Element link : doc.select("nav.search-pages a")) {
            if (!link.text().trim().startsWith(NEXT_PAGE_TEXT)) {
                continue;
            }
            String href = link.absUrl("href");
            if (isEmpty(href)) {
                href = link.attr("href");
            }
            if (!isEmpty(href)) {
                return href;
            }
        }
        return null;
    }

    private static SearchResult parseArticle(Element article) {
        // 2026-12-09 起标题从 h2 改成 div.gzk-result-head 里的 h3；旧结构仍兼容
        Element titleLink = article.selectFirst("div.gzk-result-head h3 a, h3 a, h2 a");
        if (titleLink == null) {
            return null;
        }
        String url = titleLink.absUrl("href");
        if (isEmpty(url)) {
            url = titleLink.attr("href");
        }
        if (isEmpty(url) || "#".equals(url)) {
            return null;
        }

        SearchResult result = new SearchResult();
        result.setTitle(titleLink.text().trim());
        result.setUrl(url);

        // 新版命中位置在标题旁的 span.gzk-sr-pill，不在 div.meta 里
        String hitType = textOf(article.selectFirst(".gzk-sr-pill"));

        Element meta = article.selectFirst("div.meta");
        if (meta != null) {
            Elements links = meta.select("a");
            Element node = meta.selectFirst("a.gzk-result-node");
            if (node == null && !links.isEmpty()) {
                node = links.get(0);
            }
            if (node != null) {
                result.setNodeTitle(node.text().trim());
            }

            Element author = meta.selectFirst("a.gzk-result-author");
            if (author == null && links.size() > 1) {
                author = links.get(1);
            }
            if (author != null) {
                result.setAuthor(author.text().trim());
            }

            String date = textOf(meta.selectFirst("time"));
            List<String> ownTexts = splitOwnTexts(meta.ownText());
            if (isEmpty(date) && ownTexts.size() > 0) {
                date = ownTexts.get(0);
            }
            result.setDate(date);

            if (isEmpty(hitType) && ownTexts.size() > 1) {
                hitType = ownTexts.get(1);
            }
        }
        result.setHitType(hitType);

        Element excerpt = article.selectFirst("p.excerpt");
        if (excerpt != null) {
            result.setExcerptHtml(excerpt.html());
        }

        return result;
    }

    private static List<String> splitOwnTexts(String text) {
        List<String> parts = new ArrayList<>();
        if (isEmpty(text)) {
            return parts;
        }
        for (String part : text.split("·")) {
            String trimmed = part.trim();
            if (!isEmpty(trimmed)) {
                parts.add(trimmed);
            }
        }
        return parts;
    }

    private static String textOf(Element element) {
        if (element == null) {
            return null;
        }
        String text = element.text().trim();
        return isEmpty(text) ? null : text;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
