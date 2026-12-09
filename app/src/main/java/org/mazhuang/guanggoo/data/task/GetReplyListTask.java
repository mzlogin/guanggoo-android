package org.mazhuang.guanggoo.data.task;

import org.jsoup.Connection;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.ListResult;
import org.mazhuang.guanggoo.data.entity.Reply;
import org.mazhuang.guanggoo.data.entity.Topic;
import org.mazhuang.guanggoo.util.AccessDeniedUtil;
import org.mazhuang.guanggoo.util.ConstantUtil;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author mazhuang
 * @date 2017/10/6
 */

public class GetReplyListTask extends BaseTask<ListResult<Reply>> {

    private String mUrl;

    public GetReplyListTask(String url, OnResponseListener<ListResult<Reply>> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        List<Reply> replies = new ArrayList<>();

        boolean succeed = false;
        boolean hasMore = false;
        String failureMessage = "获取回复列表失败";

        try {
            Document doc = getListDocument();

            // 用户设置了列表访问权限时网站返回 403，响应体里带明确文案。
            String accessDeniedHint = AccessDeniedUtil.extractMessage(doc);
            if (accessDeniedHint != null) {
                failureMessage = accessDeniedHint;
            } else {
                Elements elements = doc.select("div.reply-item");

                for (Element element : elements) {
                    Reply reply = new Reply();

                    Elements topicElements = element.select("span.title a");
                    if (topicElements.isEmpty()) {
                        continue;
                    }

                    Topic topic = new Topic();
                    topic.setTitle(topicElements.first().text());
                    topic.setUrl(topicElements.first().absUrl("href"));

                    reply.setTopic(topic);

                    Elements contentElements = element.select("div.content");
                    if (contentElements.isEmpty()) {
                        continue;
                    }

                    reply.setContent(contentElements.outerHtml());

                    replies.add(reply);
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
            ListResult<Reply> replyList = new ListResult<>();
            replyList.setData(replies);
            replyList.setHasMore(hasMore);
            successOnUI(replyList);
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
}
