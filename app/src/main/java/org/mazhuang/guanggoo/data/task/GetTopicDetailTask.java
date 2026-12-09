package org.mazhuang.guanggoo.data.task;

import android.text.TextUtils;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.App;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.*;

import java.util.Map;

/**
 *
 * @author mazhuang
 * @date 2017/9/17
 */

public class GetTopicDetailTask extends BaseTask<TopicDetail> {

    private String mUrl;

    public GetTopicDetailTask(String url, OnResponseListener<TopicDetail> listener) {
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

        tryFixAuthStatus(doc);

        Elements topicDetailElements = doc.select("div.topic-detail");

        if (topicDetailElements.isEmpty()) {
            failedOnUI("找不到主题详情");
            return;
        }

        Elements elements = topicDetailElements.select("div.ui-header");

        if (elements.isEmpty()) {
            failedOnUI("找不到主题元信息");
            return;
        }

        final TopicDetail topicDetail = new TopicDetail();

        final Topic topic = GetTopicListTask.createTopicFromElement(elements.first());

        topicDetail.setTopic(topic);
        topicDetail.setFavorite(parseFavorite(doc));
        topicDetail.setPollId(parsePollId(doc));

        elements = topicDetailElements.select("div.ui-content");

        if (elements.isEmpty()) {
            failedOnUI("找不到主题内容");
            return;
        }

        topicDetail.setContent(elements.first().outerHtml());

        Elements commentsElements = doc.select("div.topic-reply");

        Elements commentsHeaderElements = commentsElements.select("div.ui-header span");

        if (!commentsHeaderElements.isEmpty()) {
            String commentsCountText = commentsHeaderElements.first().text();
            if (!TextUtils.isEmpty(commentsCountText)) {
                commentsCountText = commentsCountText.replaceAll("[^\\d]", "");
                try {
                    topicDetail.setCommentsCount(Integer.parseInt(commentsCountText));
                } catch (NumberFormatException e) {
                    e.printStackTrace();
                }
            }
        }

        Map<Integer, Comment> comments = GetCommentsTask.getCommentsFromElements(commentsElements);

        topicDetail.setComments(comments);

        checkTelephoneVerified(doc);

        new GetUserProfileTask(topicDetail.getTopic().getMeta().getAuthor().getUrl(), new OnResponseListener<UserProfile>() {
            @Override
            public void onSucceed(UserProfile data) {
                if (data.isFollowed()) {
                    topicDetail.getTopic().getMeta().getAuthor().setFollowed(true);
                }
                successOnUI(topicDetail);
            }

            @Override
            public void onFailed(String msg) {
                successOnUI(topicDetail);
            }
        }).run();
    }

    /**
     * 从主题页识别投票帖并返回 pollId。网站投票区是正文外的一个占位节点：
     * <code>&lt;section class="gzk-poll" data-poll-id="135032"&gt;正在加载投票…&lt;/section&gt;</code>。
     * 非投票帖没有该节点，返回 null。
     */
    static String parsePollId(Document doc) {
        if (doc == null) {
            return null;
        }
        Element poll = doc.selectFirst("section[data-poll-id]");
        if (poll == null) {
            return null;
        }
        String pollId = poll.attr("data-poll-id").trim();
        return pollId.isEmpty() ? null : pollId;
    }

    /**
     * 从主题页解析收藏态。Jsoup 的 select() 在没命中时返回空 Elements（非 null），
     * 必须判空，否则空 data-type 会被误判为「已收藏」。
     */
    static Favorite parseFavorite(Document doc) {
        Favorite favorite = new Favorite();
        Element favouriteElement = doc.selectFirst(".J_topicFavorite");
        if (favouriteElement != null) {
            String dataType = favouriteElement.attr("data-type");
            favorite.setFavorite(dataType != null && !dataType.isEmpty()
                    && !Favorite.TYPE_NOT_FAVORITE.equals(dataType));
        }
        return favorite;
    }

    private void checkTelephoneVerified(Document doc) {
        final Elements replyCreateElements = doc.select("div.topic-reply-create");

        if (!replyCreateElements.isEmpty()) {
            mHandler.post(() -> {
                Elements noRepliesElements = replyCreateElements.first().select("div.no-replies");
                boolean telephoneVerified = true;
                if (!noRepliesElements.isEmpty()) {
                    if (noRepliesElements.text().contains("请绑定手机号后，再发言")) {
                        telephoneVerified = false;
                    }
                }
                App.getInstance().mGlobal.telephoneVerified.setValue(telephoneVerified);
            });
        }
    }
}
