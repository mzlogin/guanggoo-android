package org.mazhuang.guanggoo.util;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从网站的访问受限错误页（HTTP 403）中提取真实提示文案。
 *
 * 网站对设置了列表访问权限的用户，访问 /u/{id}/topics、/u/{id}/replies 会返回 403，
 * 但响应体是一份完整的 HTML 页，里面有明确文案：
 *   <p class="text-muted">该用户已设置主题列表的访问权限。</p>
 *   <p class="text-muted">该用户已设置回复列表的访问权限。</p>
 * Jsoup 默认对 403 直接抛异常导致这段文案丢失，App 只能报笼统的「获取列表失败」。
 * 这里把它提取出来，让 UI 显示准确提示。
 */
public final class AccessDeniedUtil {

    private static final Pattern DENIED_PATTERN =
            Pattern.compile("该用户已设置[^。！？]{0,30}访问权限。?");

    private AccessDeniedUtil() {
    }

    /**
     * 列表页读取时只有两类状态码可继续：
     * - 200：正常页面；
     * - 403：需读取响应体里的访问权限提示文案。
     * 其余（404/500 等）应作为失败处理，不能当成空列表显示「暂无内容」。
     */
    public static boolean isListStatusAcceptable(int statusCode) {
        return statusCode == 200 || statusCode == 403;
    }

    /**
     * 提取访问权限提示文案；不是访问受限页时返回 null。
     * 先查 p.text-muted（网站当前结构），再退回全文正则以兼容结构微调。
     */
    public static String extractMessage(Document doc) {
        if (doc == null) {
            return null;
        }
        Elements hints = doc.select("p.text-muted");
        for (Element hint : hints) {
            String text = hint.text().trim();
            if (DENIED_PATTERN.matcher(text).find()) {
                return text;
            }
        }
        Element body = doc.body();
        if (body == null) {
            return null;
        }
        Matcher matcher = DENIED_PATTERN.matcher(body.text());
        return matcher.find() ? matcher.group().trim() : null;
    }

    /** 提取到提示则用提示，否则用调用方的兜底文案。 */
    public static String failureMessage(Document doc, String fallback) {
        String message = extractMessage(doc);
        return message == null ? fallback : message;
    }
}
