package org.mazhuang.guanggoo.data.entity;

import lombok.Data;

/**
 * @author mazhuang
 * @date 2018/8/19
 */
@Data
public class Notification {
    // 网站在 .notification-item 上用 data-notice-kind 标记类型，
    // 这里的内部取值与 kind 解耦：0→MENTIONED，1→REPLY，3→FAVORITED，90→SYSTEM
    public static final int TYPE_MENTIONED = 1;
    public static final int TYPE_REPLY = 2;
    public static final int TYPE_FAVORITED = 3;
    public static final int TYPE_SYSTEM = 4;

    private UserProfile user;
    private Topic topic;
    private int type;
    /**
     * 正文 HTML。永远不为 null（缺失时为空串），避免 setHtml(null) 崩溃。
     */
    private String content;
    /**
     * 标题栏显示文本：主题类通知为主题标题，系统提醒为完整标题文本。
     */
    private String title;
    /**
     * 标题栏点击跳转地址：主题类为 /t/xxx，系统提醒为 /manager/points 等。
     */
    private String titleUrl;
    /**
     * 消息时间，来自 <time class="gzk-notice-time">，如 2026-12-08 00:00。
     */
    private String time;
}
