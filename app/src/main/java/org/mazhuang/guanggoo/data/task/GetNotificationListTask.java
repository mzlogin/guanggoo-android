package org.mazhuang.guanggoo.data.task;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.ListResult;
import org.mazhuang.guanggoo.data.entity.Meta;
import org.mazhuang.guanggoo.data.entity.Node;
import org.mazhuang.guanggoo.data.entity.Notification;
import org.mazhuang.guanggoo.data.entity.Topic;
import org.mazhuang.guanggoo.data.entity.User;
import org.mazhuang.guanggoo.data.entity.UserProfile;
import org.mazhuang.guanggoo.util.ConstantUtil;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author mazhuang
 * @date 2017/9/16
 */

public class GetNotificationListTask extends BaseTask<ListResult<Notification>> implements Runnable {

    private String mUrl;

    public GetNotificationListTask(String url, OnResponseListener<ListResult<Notification>> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        List<Notification> notifications = new ArrayList<>();

        boolean succeed = false;
        boolean hasMore = false;
        try {
            Document doc = get(mUrl);

            Elements elements = doc.select("div.notification-item");

            for (Element element : elements) {
                Notification notification = createNotificationFromElement(element);
                if (notification != null) {
                    notifications.add(notification);
                }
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
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (succeed) {
            ListResult<Notification> notificationList = new ListResult<>();
            notificationList.setData(notifications);
            notificationList.setHasMore(hasMore);
            successOnUI(notificationList);
        } else {
            failedOnUI("获取消息提醒列表失败");
        }
    }

    public static Notification createNotificationFromElement(Element element) {
        if (element == null) {
            return null;
        }
        Notification notification = new Notification();
        // 正文默认空串：网站「收藏了你的主题」等类型没有 div.content，
        // 若为 null，adapter 的 setHtml(null) 会抛出 NPE 导致崩溃。
        notification.setContent("");

        Element userElement = element.select("a").first();
        if (userElement != null) {
            UserProfile user = new UserProfile();
            user.setUsername(getUserName(userElement.absUrl("href")));
            user.setUrl(userElement.absUrl("href"));
            Element avatarElement = userElement.select("img").first();
            if (avatarElement != null) {
                user.setAvatar(avatarElement.attr("src"));
            }
            notification.setUser(user);
        }

        Element titleSpanElement = element.select("span.title").first();
        if (titleSpanElement != null) {
            notification.setType(parseNoticeKind(element.attr("data-notice-kind"), titleSpanElement.text()));

            // 找出标题中指向主题的链接。注意 BaseTask.fixLink() 已把相对链接 /t/123
            // 改写成绝对 URL https://www.guozaoke.com/t/123，所以必须用正则匹配路径，
            // 不能用 a[href^=/t/]（那样只匹配相对路径，真机上永远命中不了）。
            Element topicElement = findTopicLink(titleSpanElement);
            if (topicElement != null) {
                Topic topic = new Topic();
                topic.setUrl(topicElement.absUrl("href"));
                topic.setTitle(topicElement.text());

                notification.setTopic(topic);
                // 标题显示帖子标题，点击跳转到帖子
                notification.setTitle(topicElement.text());
                notification.setTitleUrl(topicElement.absUrl("href"));
            } else {
                // 无主题链接（如系统提醒）：显示完整标题文本，不设置跳转链接。
                // 系统提醒对应后台管理功能，不宜在 App 内跳转，故 titleUrl 保持 null。
                notification.setTitle(titleSpanElement.text());
            }
        }

        Element contentElement = element.select("div.content").first();
        if (contentElement != null) {
            notification.setContent(contentElement.outerHtml());
        }

        // 消息时间：<div class="gzk-notice-meta"><time class="gzk-notice-time">2026-12-08 00:00</time>
        Element timeElement = element.select("time.gzk-notice-time").first();
        if (timeElement == null) {
            timeElement = element.select("time").first();
        }
        if (timeElement != null) {
            notification.setTime(timeElement.text());
        }

        return notification;
    }

    /**
     * 在标题节点中找出指向主题的链接。兼容相对路径 /t/123 与 fixLink 后的绝对 URL。
     * 只匹配 /t/数字，避免把系统提醒的 /manager/points 或用户主页当成主题。
     */
    private static Element findTopicLink(Element titleSpan) {
        Elements links = titleSpan.select("a[href]");
        for (Element link : links) {
            if (link.attr("href").contains("/t/")
                    && link.attr("href").matches(".*/t/\\d+.*")) {
                return link;
            }
        }
        return null;
    }

    /**
     * 从用户主页 URL 提取用户名。不依赖 android.text.TextUtils，便于本地单测。
     */
    private static String getUserName(String url) {
        if (url == null || url.length() == 0) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/(u|user)/(\\w+)").matcher(url);
        return m.find() ? m.group(2) : null;
    }

    /**
     * 判定通知类型。优先使用网站新增的 data-notice-kind，缺失时回退到标题文本判断。
     *
     * @param kind  节点上的 data-notice-kind 属性值，可能为空
     * @param title span.title 的文本
     * @return Notification.TYPE_*
     */
    public static int parseNoticeKind(String kind, String title) {
        if (kind != null) {
            switch (kind.trim()) {
                case "0":
                    return Notification.TYPE_MENTIONED;
                case "1":
                    return Notification.TYPE_REPLY;
                case "3":
                    return Notification.TYPE_FAVORITED;
                case "90":
                    return Notification.TYPE_SYSTEM;
                default:
                    break;
            }
        }

        // 兼容旧版页面（没有 data-notice-kind）
        if (title != null) {
            if (title.contains("中提到了你")) {
                return Notification.TYPE_MENTIONED;
            }
            if (title.contains("收藏了你的主题")) {
                return Notification.TYPE_FAVORITED;
            }
            if (title.contains("系统提醒") || title.contains("积分管理")) {
                return Notification.TYPE_SYSTEM;
            }
        }
        return Notification.TYPE_REPLY;
    }
}
