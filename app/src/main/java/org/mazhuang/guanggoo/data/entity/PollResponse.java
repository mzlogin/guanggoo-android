package org.mazhuang.guanggoo.data.entity;

import com.google.gson.annotations.SerializedName;

/**
 * 投票接口的 JSON 响应包装。
 *
 * 网站返回形态：
 * - 成功：{"ok": true, "data": {...}}
 * - 失败：{"ok": false, "message": "..."}（HTTP 状态可能是 403，但响应体仍是 JSON）
 *
 * 判成功必须校验 ok 字段，不能只看 HTTP 状态码。
 *
 * @author mazhuang
 */
public class PollResponse {

    @SerializedName("ok")
    private boolean ok;

    @SerializedName("message")
    private String message;

    @SerializedName("data")
    private Poll data;

    public boolean isOk() {
        return ok;
    }

    public void setOk(boolean ok) {
        this.ok = ok;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Poll getData() {
        return data;
    }

    public void setData(Poll data) {
        this.data = data;
    }

    /** 失败提示文案：优先用服务端 message，兜底给一句人话 */
    public String failureMessage(String fallback) {
        return message != null && !message.trim().isEmpty() ? message : fallback;
    }
}
