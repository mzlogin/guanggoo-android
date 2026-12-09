package org.mazhuang.guanggoo.data.task;

import android.text.TextUtils;

import com.google.gson.Gson;

import org.jsoup.Connection;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.Poll;
import org.mazhuang.guanggoo.data.entity.PollResponse;
import org.mazhuang.guanggoo.util.ConstantUtil;

/**
 * 读取主题投票数据：<code>GET /api/polls/{pollId}</code>。
 *
 * 网站正文里的 &lt;section class="gzk-poll"&gt; 只是占位符，真实投票内容由前端 JS
 * 异步拉取这个接口渲染。App 必须自己请求该接口才能拿到问题、选项与投票状态。
 *
 * 响应是 JSON（application/json），必须 ignoreContentType(true)，否则 Jsoup 抛
 * UnsupportedMimeTypeException；判成功要看 ok 字段，不能只看 HTTP 200。
 *
 * @author mazhuang
 */
public class GetPollTask extends BaseTask<Poll> {

    private final String mPollId;

    public GetPollTask(String pollId, OnResponseListener<Poll> listener) {
        super(listener);
        mPollId = pollId;
    }

    @Override
    public void run() {
        if (TextUtils.isEmpty(mPollId)) {
            failedOnUI("投票数据不存在");
            return;
        }

        String url = String.format(ConstantUtil.POLL_URL, mPollId);

        try {
            Connection.Response response = getConnection(url)
                    .ignoreContentType(true)
                    .header("Accept", "application/json")
                    .method(Connection.Method.GET)
                    .execute();

            PollResponse pollResponse = new Gson().fromJson(response.body(), PollResponse.class);
            if (pollResponse != null && pollResponse.isOk() && pollResponse.getData() != null) {
                successOnUI(pollResponse.getData());
                return;
            }

            failedOnUI(pollResponse == null ? "加载投票失败"
                    : pollResponse.failureMessage("加载投票失败"));
        } catch (Exception e) {
            e.printStackTrace();
            failedOnUI(errorMessage(e, "加载投票失败"));
        }
    }
}
