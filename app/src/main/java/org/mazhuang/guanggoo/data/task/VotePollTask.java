package org.mazhuang.guanggoo.data.task;

import android.text.TextUtils;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import org.jsoup.Connection;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.Poll;
import org.mazhuang.guanggoo.data.entity.PollResponse;
import org.mazhuang.guanggoo.util.ConstantUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 参与 / 修改 / 撤回投票：<code>POST /api/polls/{pollId}/vote</code>。
 *
 * 网站前端 JS 的请求形态：
 * - Content-Type: application/json，body 为 {"choices":[1,2],"revision":N}
 * - Header X-XSRFToken 取 cookie _xsrf（去掉可能的引号）
 * - 撤回投票时 choices 传空数组 []
 * - 响应同样是 {"ok":bool,"message":...,"data":{...}} 的 JSON；成功时 data 是最新投票状态
 *
 * @author mazhuang
 */
public class VotePollTask extends BaseTask<Poll> {

    private final String mPollId;
    private final List<Integer> mChoices;
    private final int mRevision;

    /** Gson 序列化请求体，保持 snake_case 之外的简洁字段名 */
    private static class VoteBody {
        @SerializedName("choices")
        final List<Integer> choices;
        @SerializedName("revision")
        final int revision;

        VoteBody(List<Integer> choices, int revision) {
            this.choices = choices;
            this.revision = revision;
        }
    }

    public VotePollTask(String pollId, List<Integer> choices, int revision,
                        OnResponseListener<Poll> listener) {
        super(listener);
        mPollId = pollId;
        mChoices = choices;
        mRevision = revision;
    }

    @Override
    public void run() {
        if (TextUtils.isEmpty(mPollId)) {
            failedOnUI("投票数据不存在");
            return;
        }

        String url = String.format(ConstantUtil.VOTE_POLL_URL, mPollId);
        String body = new Gson().toJson(new VoteBody(mChoices, mRevision));

        String xsrf = getXsrf();
        if (xsrf != null) {
            xsrf = xsrf.replace("\"", "").trim();
        }

        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/json");
        if (!TextUtils.isEmpty(xsrf)) {
            headers.put("X-XSRFToken", xsrf);
        }

        Map<String, String> cookies = getCookies();
        if (!TextUtils.isEmpty(xsrf) && !cookies.containsKey(ConstantUtil.KEY_XSRF)) {
            cookies.put(ConstantUtil.KEY_XSRF, xsrf);
        }

        try {
            Connection.Response response = getConnection(url)
                    .cookies(cookies)
                    .headers(headers)
                    .ignoreContentType(true)
                    .requestBody(body)
                    .method(Connection.Method.POST)
                    .execute();

            PollResponse pollResponse = new Gson().fromJson(response.body(), PollResponse.class);
            if (pollResponse != null && pollResponse.isOk() && pollResponse.getData() != null) {
                successOnUI(pollResponse.getData());
                return;
            }

            failedOnUI(pollResponse == null ? "投票失败，请稍后重试"
                    : pollResponse.failureMessage("投票失败，请稍后重试"));
        } catch (Exception e) {
            e.printStackTrace();
            failedOnUI(errorMessage(e, "投票失败，请稍后重试"));
        }
    }
}
