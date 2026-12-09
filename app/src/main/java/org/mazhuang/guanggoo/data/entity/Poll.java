package org.mazhuang.guanggoo.data.entity;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/**
 * 主题投票数据。对应 <code>/api/polls/{pollId}</code> 返回的 data 对象。
 *
 * 该接口由网站前端 JS (topic-poll-*.js) 异步加载，服务端字段全部为 snake_case，
 * 这里用 Gson 注解映射，并内置一份纯 Java 的状态判断逻辑，便于本地单测。
 *
 * @author mazhuang
 */
public class Poll {

    public static final String RESULTS_ALWAYS = "always";
    public static final String RESULTS_AFTER_CLOSE = "after_close";

    @SerializedName("question")
    private String question;

    @SerializedName("options")
    private List<Option> options = new ArrayList<>();

    @SerializedName("max_choices")
    private int maxChoices = 1;

    @SerializedName("public")
    private boolean publicVote;

    @SerializedName("revote")
    private boolean revote;

    @SerializedName("results")
    private String results;

    @SerializedName("show_results")
    private boolean showResults;

    @SerializedName("closes_at")
    private long closesAt;

    @SerializedName("closed")
    private boolean closed;

    @SerializedName("voters")
    private int voters;

    /** 当前用户已投的选项 position 列表，空数组表示未投票 */
    @SerializedName("mine")
    private List<Integer> mine = new ArrayList<>();

    /** 乐观锁版本号，提交改票/撤回时必须带回，否则服务端拒绝 */
    @SerializedName("revision")
    private int revision;

    @SerializedName("can_vote")
    private boolean canVote;

    /** 管理员功能，App 端不实现，仅保留字段兼容解析 */
    @SerializedName("can_close")
    private boolean canClose;

    @SerializedName("server_now")
    private long serverNow;

    @SerializedName("logged_in")
    private boolean loggedIn;

    @SerializedName("read_only")
    private boolean readOnly;

    public static class Option {
        @SerializedName("position")
        private int position;

        @SerializedName("label")
        private String label;

        @SerializedName("votes")
        private int votes;

        @SerializedName("percent")
        private double percent;

        public int getPosition() {
            return position;
        }

        public void setPosition(int position) {
            this.position = position;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public int getVotes() {
            return votes;
        }

        public void setVotes(int votes) {
            this.votes = votes;
        }

        public double getPercent() {
            return percent;
        }

        public void setPercent(double percent) {
            this.percent = percent;
        }

        /**
         * 展示用百分比：去掉无意义的小数尾零（11.0 -> "11"，9.5 -> "9.5"）。
         * 网站 JS 直接拼 percent + '%'，Java 的 double 会多余显示 ".0"，这里抹平。
         */
        public String formatPercent() {
            if (percent == Math.rint(percent)) {
                return String.valueOf((long) percent);
            }
            return String.valueOf(percent);
        }
    }

    /** 是否已经投过票：mine 非空。Jsoup/Gson 都可能给出 null，需要判空。 */
    public boolean hasVoted() {
        return mine != null && !mine.isEmpty();
    }

    public boolean isMine(int position) {
        return mine != null && mine.contains(position);
    }

    public boolean isSingleChoice() {
        return maxChoices <= 1;
    }

    /**
     * 是否可投票 / 改票。与网站 JS 的 canChange 保持一致：
     * can_vote && (!mine.length || revote)
     */
    public boolean canChangeVote() {
        return canVote && (!hasVoted() || revote);
    }

    /** 是否可撤回投票：can_vote && mine.length && revote */
    public boolean canWithdraw() {
        return canVote && hasVoted() && revote;
    }

    /**
     * 首屏是否直接显示结果。网站 JS: mode = mine.length || closed ? 'results' : 'vote'，
     * showing = mode === 'results' && show_results。
     */
    public boolean shouldShowResultsOnLoad() {
        return (hasVoted() || closed) && showResults;
    }

    /** 用户是否有权点「查看结果」（结果可展示，且当前还没在结果态） */
    public boolean canViewResults(boolean showingResults) {
        return showResults && !showingResults;
    }

    /** 结果态下是否允许切回投票态（改票/参与投票） */
    public boolean canBackToVote(boolean showingResults) {
        return showingResults && canChangeVote();
    }

    /** 结果是否要等到投票结束才展示 */
    public boolean isResultsAfterClose() {
        return RESULTS_AFTER_CLOSE.equals(results);
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public List<Option> getOptions() {
        return options;
    }

    public void setOptions(List<Option> options) {
        this.options = options;
    }

    public int getMaxChoices() {
        return maxChoices;
    }

    public void setMaxChoices(int maxChoices) {
        this.maxChoices = maxChoices;
    }

    public boolean isPublicVote() {
        return publicVote;
    }

    public void setPublicVote(boolean publicVote) {
        this.publicVote = publicVote;
    }

    public boolean isRevote() {
        return revote;
    }

    public void setRevote(boolean revote) {
        this.revote = revote;
    }

    public String getResults() {
        return results;
    }

    public void setResults(String results) {
        this.results = results;
    }

    public boolean isShowResults() {
        return showResults;
    }

    public void setShowResults(boolean showResults) {
        this.showResults = showResults;
    }

    public long getClosesAt() {
        return closesAt;
    }

    public void setClosesAt(long closesAt) {
        this.closesAt = closesAt;
    }

    public boolean isClosed() {
        return closed;
    }

    public void setClosed(boolean closed) {
        this.closed = closed;
    }

    public int getVoters() {
        return voters;
    }

    public void setVoters(int voters) {
        this.voters = voters;
    }

    public List<Integer> getMine() {
        return mine;
    }

    public void setMine(List<Integer> mine) {
        this.mine = mine;
    }

    public int getRevision() {
        return revision;
    }

    public void setRevision(int revision) {
        this.revision = revision;
    }

    public boolean isCanVote() {
        return canVote;
    }

    public void setCanVote(boolean canVote) {
        this.canVote = canVote;
    }

    public boolean isCanClose() {
        return canClose;
    }

    public void setCanClose(boolean canClose) {
        this.canClose = canClose;
    }

    public long getServerNow() {
        return serverNow;
    }

    public void setServerNow(long serverNow) {
        this.serverNow = serverNow;
    }

    public boolean isLoggedIn() {
        return loggedIn;
    }

    public void setLoggedIn(boolean loggedIn) {
        this.loggedIn = loggedIn;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }
}
