package org.mazhuang.guanggoo.data.task;

import android.text.TextUtils;

import com.google.gson.Gson;

import org.jsoup.Connection;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.FavoriteResponse;
import org.mazhuang.guanggoo.util.ConstantUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * 收藏 / 取消收藏。
 *
 * 网站契约（2026-12-08 实测）：
 * - POST /favorite?topic_id=xxx 或 /unfavorite?topic_id=xxx
 * - xsrf 只要与 cookie 中的值一致，放 query / form body / X-XSRFToken 头均可；
 *   这里沿用 VoteCommentTask 的 form body 方式
 * - 响应体为 JSON：{"success":1,"message":"...","favorited":false,"count":0}
 * - 关键：Jsoup 默认拒绝 application/json 响应，必须 ignoreContentType(true)，
 *   否则抛 UnsupportedMimeTypeException —— 这才是旧代码提示「失败」的真正原因
 *
 * @author guofeng007
 * @date 2017/9/26
 */
public class FavouriteTask extends BaseTask<String> {

    private final String mUrl;

    public FavouriteTask(String url, OnResponseListener<String> listener) {
        super(listener);
        mUrl = url;
    }

    @Override
    public void run() {
        String xsrf = getXsrf();

        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/json, text/javascript, */*; q=0.01");
        headers.put("Content-Type", "application/x-www-form-urlencoded");

        Map<String, String> data = new HashMap<>();
        data.put(ConstantUtil.KEY_XSRF, xsrf);

        Map<String, String> cookies = getCookies();
        if (!TextUtils.isEmpty(xsrf) && !cookies.containsKey(ConstantUtil.KEY_XSRF)) {
            cookies.put(ConstantUtil.KEY_XSRF, xsrf);
        }

        try {
            Connection.Response res = Jsoup.connect(mUrl)
                    .cookies(cookies)
                    .headers(headers)
                    .data(data)
                    .ignoreContentType(true)
                    .method(Connection.Method.POST)
                    .execute();

            if (res.statusCode() == ConstantUtil.HTTP_STATUS_200
                    || res.statusCode() == ConstantUtil.HTTP_STATUS_302) {
                FavoriteResponse response = new Gson().fromJson(res.body(), FavoriteResponse.class);
                if (response != null && response.getSuccess() == 1) {
                    successOnUI("成功");
                    return;
                }
                failedOnUI(messageFor(response == null ? null : response.getMessage()));
                return;
            }
        } catch (HttpStatusException e) {
            e.printStackTrace();
            if (e.getStatusCode() == 403) {
                failedOnUI("登录状态已失效，请重新登录");
            } else {
                failedOnUI(errorMessage(e, "操作失败，请稍后重试"));
            }
            return;
        } catch (Exception e) {
            e.printStackTrace();
            failedOnUI(errorMessage(e, "操作失败，请稍后重试"));
            return;
        }

        failedOnUI("操作失败，请稍后重试");
    }

    /**
     * 把网站返回的错误码映射为用户可读文案。
     * 未知错误码保留原文，便于反馈问题时定位。
     */
    static String messageFor(String code) {
        if (code == null || code.isEmpty()) {
            return "操作失败，请稍后重试";
        }
        switch (code) {
            case "topic_not_exist":
                return "主题不存在";
            case "can_not_favorite_your_topic":
                return "不能收藏自己的主题";
            case "already_favorited":
                return "之前已经收藏过了";
            case "not_been_favorited":
                return "之前还没有收藏过";
            case "user_not_login":
                return "请先登录再进行收藏";
            default:
                return code;
        }
    }
}
