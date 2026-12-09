package org.mazhuang.guanggoo.data.task;

import org.jsoup.Connection;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.ListResult;
import org.mazhuang.guanggoo.data.entity.Meta;
import org.mazhuang.guanggoo.data.entity.Node;
import org.mazhuang.guanggoo.data.entity.Topic;
import org.mazhuang.guanggoo.data.entity.User;
import org.mazhuang.guanggoo.util.AccessDeniedUtil;
import org.mazhuang.guanggoo.util.ConstantUtil;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author mazhuang
 * @date 2017/9/16
 */

public class GetTopicListTask extends BaseTask<ListResult<Topic>> implements Runnable {

    private String mUrl;

    public GetTopicListTask(String url, OnResponseListener<ListResult<Topic>> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        List<Topic> topics = new ArrayList<>();

        boolean succeed = false;
        boolean hasMore = false;
        String failureMessage = "获取主题列表失败";
        try {
            Document doc = getListDocument();

            // 用户设置了列表访问权限时网站返回 403，响应体里带明确文案。
            // HttpStatusException 会带响应体，这里也能拿到；用工具提取后给出准确提示。
            String accessDeniedHint = AccessDeniedUtil.extractMessage(doc);
            if (accessDeniedHint != null) {
                failureMessage = accessDeniedHint;
            } else {
                tryFixAuthStatus(doc);

                Elements elements = doc.select("div.topic-item");

                for (Element element : elements) {
                    Topic topic = createTopicFromElement(element);
                    topics.add(topic);
                }

                succeed = true;

                Elements paginationElements = doc.select("ul.pagination");
                if (!paginationElements.isEmpty()) {
                    Elements disabledElements = paginationElements.select("li.disabled");
                    if (disabledElements.isEmpty()) {
                        hasMore = true;
                    } else if (disabledElements.last() != null) {
                        Elements disableLinkElements = disabledElements.last().select("a");
                        if (!ConstantUtil.NEXT_PAGE.equals(disableLinkElements.text())) {
                            hasMore = true;
                        }
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (succeed) {
            ListResult<Topic> topicList = new ListResult<>();
            topicList.setData(topics);
            topicList.setHasMore(hasMore);
            successOnUI(topicList);
        } else {
            failedOnUI(failureMessage);
        }
    }

    /**
     * 读取列表页。用 ignoreHttpErrors + execute 拿到 403 响应体里的真实提示，
     * 之后由调用方决定是报权限提示还是继续解析。网络异常仍会抛出。
     */
    private Document getListDocument() throws java.io.IOException {
        Connection.Response response = getConnection(mUrl)
                .ignoreHttpErrors(true)
                .execute();
        // 403 要读响应体里的权限提示；其余非 200 状态（404/500）按失败处理，
        // 否则错误页会被当成空列表显示「暂无内容」。
        if (!AccessDeniedUtil.isListStatusAcceptable(response.statusCode())) {
            throw new java.io.IOException("HTTP status " + response.statusCode());
        }
        Document doc = response.parse();
        checkNotification(doc);
        return fixLink(doc);
    }

    public static Topic createTopicFromElement(Element element) {
        Topic topic = new Topic();

        Element titleElement = element.select("h3.title").select("a").first();
        if (titleElement != null) {
            // 主题列表页
            topic.setTitle(titleElement.text());
        } else {
            // 主题详情页
            titleElement = element.select("h3.title").first();
            if (titleElement != null) {
                topic.setTitle(titleElement.text());
            }
        }
        if (titleElement != null) {
            topic.setUrl(titleElement.absUrl("href"));
        }

        topic.setAvatar(element.select("img.avatar").attr("src"));

        Element metaElement = element.select("div.meta").first();
        Meta meta = createMetaFromElement(metaElement);

        topic.setMeta(meta);

        Elements countElements = element.select("div.count");
        if (!countElements.isEmpty()) {
            Element countLink = countElements.first().select("a").first();
            topic.setCount(parseCount(countLink == null ? countElements.first().text() : countLink.text()));
        }

        return topic;
    }

    private static int parseCount(String text) {
        try {
            return Integer.parseInt(text.replaceAll("[^\\d]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private static Meta createMetaFromElement(Element element) {
        Meta meta = new Meta();

        Node node = new Node();
        User user = new User();

        if (element != null) {
            Element nodeElement = element.select("span.node").select("a").first();
            if (nodeElement != null) {
                node.setTitle(nodeElement.text());
                node.setUrl(nodeElement.absUrl("href"));
            }

            Element userElement = element.select("span.username").select("a").first();
            if (userElement != null) {
                user.setUsername(userElement.text());
                user.setUrl(userElement.absUrl("href"));
            }

            // 主题列表页
            Elements lastTouchedElement = element.select("span.last-touched");
            if (lastTouchedElement.isEmpty()) {
                // 主题详情页
                lastTouchedElement = element.select("span.last-reply-time");
            }
            meta.setLastTouched(lastTouchedElement.text());

            Elements createdTimeElement = element.select("span.created-time");
            meta.setCreatedTime(createdTimeElement.text());

            Element lastReplyUserElement = element.select("span.last-reply-username").select("a").first();
            if (lastReplyUserElement != null) {
                User lastReplyUser = new User();
                lastReplyUser.setUsername(lastReplyUserElement.select("strong").text());
                lastReplyUser.setUrl(lastReplyUserElement.absUrl("href"));

                meta.setLastReplyUser(lastReplyUser);
            }
        }

        meta.setNode(node);
        meta.setAuthor(user);

        return meta;
    }
}
