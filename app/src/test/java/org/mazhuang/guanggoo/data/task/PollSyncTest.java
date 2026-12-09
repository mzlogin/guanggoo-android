package org.mazhuang.guanggoo.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.jsoup.Jsoup;
import org.mazhuang.guanggoo.data.entity.Poll;
import org.mazhuang.guanggoo.data.entity.PollResponse;
import org.junit.Test;

/**
 * 主题投票功能同步的回归测试。
 * 使用 2026-12-09 实测的 /api/polls/{id} JSON 结构与主题页 HTML fixture，不访问网络。
 */
public class PollSyncTest {

    /** 匿名访问 /t/135032 的非投票帖与投票帖正文结构 */
    private static final String POLL_SECTION =
            "<div class='topic-detail'><div class='ui-content'><p>你吃过的热干面，哪一家更好吃呢</p></div>"
                    + "<section class='gzk-poll' data-poll-id='135032' aria-label='主题投票'>"
                    + "<p role='status'>正在加载投票…</p></section></div>";

    private static final String NO_POLL_SECTION =
            "<div class='topic-detail'><div class='ui-content'><p>普通帖子正文</p></div></div>";

    /** 匿名（未登录、未投票）时的真实响应 data */
    private static final String ANON_JSON =
            "{" +
            "\"question\":\"哪一家的热干面更好吃？\"," +
            "\"options\":[" +
            " {\"position\":1,\"label\":\"德华楼\",\"votes\":22,\"percent\":11.0}," +
            " {\"position\":2,\"label\":\"蔡林记\",\"votes\":38,\"percent\":19.0}," +
            " {\"position\":3,\"label\":\"蔡明纬\",\"votes\":19,\"percent\":9.5}," +
            " {\"position\":4,\"label\":\"襄阳牛肉面\",\"votes\":30,\"percent\":15.0}," +
            " {\"position\":5,\"label\":\"其他\",\"votes\":91,\"percent\":45.5}" +
            "]," +
            "\"max_choices\":1,\"public\":false,\"revote\":true,\"results\":\"always\"," +
            "\"show_results\":true,\"closes_at\":1797327720,\"closed\":false,\"voters\":200," +
            "\"mine\":[],\"revision\":1,\"can_vote\":false,\"can_close\":false," +
            "\"server_now\":1796826790,\"logged_in\":false" +
            "}";

    /** 已登录、已投票（多选、可改票）的响应 data */
    private static final String VOTED_MULTI_JSON =
            "{" +
            "\"question\":\"选几个？\"," +
            "\"options\":[" +
            " {\"position\":1,\"label\":\"A\",\"votes\":10,\"percent\":50.0}," +
            " {\"position\":2,\"label\":\"B\",\"votes\":8,\"percent\":40.0}," +
            " {\"position\":3,\"label\":\"C\",\"votes\":2,\"percent\":10.0}" +
            "]," +
            "\"max_choices\":2,\"public\":true,\"revote\":true,\"results\":\"always\"," +
            "\"show_results\":true,\"closes_at\":1797327720,\"closed\":false,\"voters\":20," +
            "\"mine\":[1,3],\"revision\":3,\"can_vote\":true,\"can_close\":false," +
            "\"server_now\":1796826790,\"logged_in\":true" +
            "}";

    /** 已结束、不可改票、结果延后到结束才展示（但这里已结束故 show_results=true） */
    private static final String CLOSED_JSON =
            "{" +
            "\"question\":\"结束的投票\"," +
            "\"options\":[{\"position\":1,\"label\":\"A\",\"votes\":5,\"percent\":100.0}]," +
            "\"max_choices\":1,\"public\":false,\"revote\":false,\"results\":\"always\"," +
            "\"show_results\":true,\"closes_at\":1,\"closed\":true,\"voters\":5," +
            "\"mine\":[],\"revision\":2,\"can_vote\":false,\"can_close\":true," +
            "\"server_now\":2,\"logged_in\":false" +
            "}";

    private Poll parse(String dataJson) {
        return new Gson().fromJson(dataJson, Poll.class);
    }

    @Test
    public void parsePollIdFromSection() {
        assertEquals("135032",
                GetTopicDetailTask.parsePollId(Jsoup.parse(POLL_SECTION)));
    }

    @Test
    public void parsePollIdReturnsNullForNormalTopic() {
        assertNull(GetTopicDetailTask.parsePollId(Jsoup.parse(NO_POLL_SECTION)));
    }

    @Test
    public void parsePollIdReturnsNullForEmptyAttribute() {
        String html = "<section class='gzk-poll' data-poll-id='  '></section>";
        assertNull(GetTopicDetailTask.parsePollId(Jsoup.parse(html)));
    }

    @Test
    public void parsePollIdReturnsNullForNullDocument() {
        assertNull(GetTopicDetailTask.parsePollId(null));
    }

    @Test
    public void gsonMapsSnakeCaseFields() {
        Poll poll = parse(ANON_JSON);
        assertEquals("哪一家的热干面更好吃？", poll.getQuestion());
        assertEquals(5, poll.getOptions().size());
        assertEquals(1, poll.getMaxChoices());
        assertEquals(200, poll.getVoters());
        assertEquals(1, poll.getRevision());
        assertTrue(poll.isRevote());
        assertFalse(poll.isPublicVote());
        assertTrue(poll.isShowResults());
        assertFalse(poll.isClosed());
        assertFalse(poll.isLoggedIn());
        assertFalse(poll.isCanVote());
        assertFalse(poll.isCanClose());
    }

    @Test
    public void anonymousNotVotedShowsVoteUi() {
        Poll poll = parse(ANON_JSON);
        assertFalse(poll.hasVoted());
        assertTrue(poll.isSingleChoice());
        assertFalse(poll.shouldShowResultsOnLoad());
        // 未登录 can_vote=false，不能投票
        assertFalse(poll.canChangeVote());
        assertFalse(poll.canWithdraw());
        // 但匿名也允许「查看结果」
        assertTrue(poll.canViewResults(false));
        assertFalse(poll.canBackToVote(false));
    }

    @Test
    public void votedMultiCanViewResultsAndModify() {
        Poll poll = parse(VOTED_MULTI_JSON);
        assertTrue(poll.hasVoted());
        assertTrue(poll.isMine(1));
        assertTrue(poll.isMine(3));
        assertFalse(poll.isMine(2));
        assertFalse(poll.isSingleChoice());
        assertEquals(2, poll.getMaxChoices());
        // 已投票 -> 首屏结果态
        assertTrue(poll.shouldShowResultsOnLoad());
        // revote=true 且 can_vote=true，可改票、可撤回
        assertTrue(poll.canChangeVote());
        assertTrue(poll.canWithdraw());
        assertTrue(poll.canBackToVote(true));
        assertFalse(poll.canViewResults(true));
    }

    @Test
    public void cannotModifyWhenRevoteDisabled() {
        Poll poll = parse(CLOSED_JSON);
        assertFalse(poll.hasVoted());
        assertTrue(poll.isClosed());
        assertTrue(poll.shouldShowResultsOnLoad());
        assertFalse(poll.canChangeVote());
        assertFalse(poll.canWithdraw());
    }

    @Test
    public void formatPercentTrimsTrailingZero() {
        Poll poll = parse(ANON_JSON);
        assertEquals("11", poll.getOptions().get(0).formatPercent());
        assertEquals("9.5", poll.getOptions().get(2).formatPercent());
        assertEquals("45.5", poll.getOptions().get(4).formatPercent());
    }

    @Test
    public void nullMineIsTreatedAsNotVoted() {
        String json = "{\"question\":\"q\",\"options\":[],\"mine\":null," +
                "\"max_choices\":1,\"can_vote\":true,\"revote\":true,\"show_results\":true}";
        Poll poll = parse(json);
        assertFalse(poll.hasVoted());
        assertFalse(poll.isMine(1));
        assertTrue(poll.getMine() == null || poll.getMine().isEmpty());
    }

    @Test
    public void failureResponseUsesServerMessageAndFallback() {
        PollResponse resp = new Gson().fromJson(
                "{\"ok\":false,\"message\":\"暂时无法完成，请刷新后重试\"}", PollResponse.class);
        assertFalse(resp.isOk());
        assertNull(resp.getData());
        assertEquals("暂时无法完成，请刷新后重试", resp.failureMessage("兜底"));

        PollResponse empty = new Gson().fromJson("{\"ok\":false,\"message\":\"  \"}", PollResponse.class);
        assertEquals("兜底", empty.failureMessage("兜底"));
    }

    @Test
    public void successResponseWrapsPollData() {
        PollResponse resp = new Gson().fromJson(
                "{\"ok\":true,\"data\":" + ANON_JSON + "}", PollResponse.class);
        assertTrue(resp.isOk());
        assertTrue(resp.getData() != null);
        assertEquals(5, resp.getData().getOptions().size());
    }

    @Test
    public void resultsAfterClosePolicy() {
        Poll poll = parse("{\"results\":\"after_close\",\"show_results\":false}");
        assertTrue(poll.isResultsAfterClose());
        assertFalse(poll.isShowResults());
    }
}
