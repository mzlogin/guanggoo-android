package org.mazhuang.guanggoo.data.entity;

import lombok.Data;

/**
 *
 * @author Lenovo
 * @date 2017/9/29
 */
@Data
public class UserProfile {
    /**
     * 用户名（ID）
     */
    private String username;

    /**
     * 个人资料页 URL
     */
    private String url;

    /**
     * 头像图片地址
     */
    private String avatar;

    /**
     * 社区第多少号用户
     */
    private String number;

    /**
     * 注册时间
     */
    private String since;

    /**
     * 个人签名（新版用户页的 p.gzk-card-signature；可为空）
     */
    private String signature;

    /**
     * 是否已经关注
     */
    private boolean followed;

    /**
     * 是否已经屏蔽
     */
    private boolean blocked;

    public boolean isValid() {
        return isNotEmpty(avatar) && isNotEmpty(url) && isNotEmpty(username)
                && isNotEmpty(since) && isNotEmpty(number);
    }

    private static boolean isNotEmpty(String s) {
        return s != null && s.length() > 0;
    }
}
