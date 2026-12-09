package org.mazhuang.guanggoo.topicdetail;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatCheckBox;
import androidx.appcompat.widget.AppCompatRadioButton;
import androidx.core.widget.CompoundButtonCompat;

import org.mazhuang.guanggoo.R;
import org.mazhuang.guanggoo.data.entity.Poll;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import butterknife.BindView;
import butterknife.ButterKnife;

/**
 * 主题投票卡片。承担两态渲染：
 * - 投票态：单选/多选选项 +「投票 / 保存改票」+「查看结果」等按钮；
 * - 结果态：每个选项的进度条 + 票数/百分比，自己投的选项打勾。
 *
 * 只负责展示与收集用户选择，网络请求通过 {@link Callback} 交给 Presenter。
 * 状态判断（是否已投、能否改票、首屏是否显示结果等）复用 {@link Poll} 的纯 Java 方法。
 *
 * @author mazhuang
 */
public class PollView extends LinearLayout {

    public interface Callback {
        /** 提交投票 / 改票 / 撤回（choices 为空即撤回） */
        void onVote(List<Integer> choices, int revision);

        /** 未登录时点投票，引导登录 */
        void onRequireLogin();

        /** 未勾选任何选项 */
        void onSelectNone();

        /** 多选超过上限 */
        void onSelectTooMany(int max);
    }

    @BindView(R.id.poll_question) TextView mQuestionView;
    @BindView(R.id.poll_meta) TextView mMetaView;
    @BindView(R.id.poll_voters) TextView mVotersView;
    @BindView(R.id.poll_options) LinearLayout mOptionsContainer;
    @BindView(R.id.poll_note) TextView mNoteView;
    @BindView(R.id.poll_actions) LinearLayout mActionsContainer;

    private Poll mPoll;
    private Callback mCallback;
    private boolean mShowingResults;
    /** 投票态下用户勾选的 position */
    private final List<Integer> mSelected = new ArrayList<>();

    public PollView(Context context) {
        this(context, null);
    }

    public PollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_poll, this, true);
        ButterKnife.bind(this);
    }

    public void setCallback(Callback callback) {
        mCallback = callback;
    }

    /** 绑定数据并渲染。已投票 / 已结束 / 首屏直接显示结果。 */
    public void setPoll(Poll poll) {
        mPoll = poll;
        if (poll == null) {
            setVisibility(View.GONE);
            return;
        }
        setVisibility(View.VISIBLE);
        mShowingResults = poll.shouldShowResultsOnLoad();
        mSelected.clear();
        if (poll.getMine() != null) {
            mSelected.addAll(poll.getMine());
        }
        render();
    }

    /** 投票提交成功后用服务端最新数据刷新 */
    public void onVoteSucceed(Poll poll) {
        setPoll(poll);
    }

    private void render() {
        if (mPoll == null) {
            return;
        }
        mQuestionView.setText(mPoll.getQuestion());
        mMetaView.setText(buildMetaText());
        mVotersView.setText(getResources().getString(
                R.string.poll_voters_format, mPoll.getVoters()));
        renderOptions();
        renderNote();
        renderActions();
    }

    private String buildMetaText() {
        String kind = mPoll.isSingleChoice()
                ? getResources().getString(R.string.poll_single_choice)
                : getResources().getString(R.string.poll_multi_choice, mPoll.getMaxChoices());
        String privacy = mPoll.isPublicVote()
                ? getResources().getString(R.string.poll_public_hint)
                : getResources().getString(R.string.poll_anonymous_hint);
        String time = mPoll.isClosed()
                ? getResources().getString(R.string.poll_closed)
                : getResources().getString(R.string.poll_deadline_prefix) + " " + formatTime(mPoll.getClosesAt());
        return kind + " · " + privacy + "\n" + time;
    }

    private String formatTime(long seconds) {
        try {
            return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(seconds * 1000L));
        } catch (Exception e) {
            return "";
        }
    }

    private void renderOptions() {
        mOptionsContainer.removeAllViews();
        List<Poll.Option> options = mPoll.getOptions();
        if (options == null) {
            return;
        }

        // App 主题 colorAccent 是白色，原生 CheckBox/RadioButton 的选中框在白底卡片上会看不见。
        // 显式着色：选中=主蓝、未选中=浅灰，保证选中态清晰可辨。
        ColorStateList optionTint = new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_checked},
                        new int[]{}
                },
                new int[]{
                        getResources().getColor(R.color.main),
                        getResources().getColor(R.color.advance)
                });

        if (mShowingResults) {
            for (Poll.Option option : options) {
                mOptionsContainer.addView(createResultRow(option));
            }
            return;
        }

        if (mPoll.isSingleChoice()) {
            RadioGroup group = new RadioGroup(getContext());
            group.setOrientation(RadioGroup.VERTICAL);
            for (Poll.Option option : options) {
                AppCompatRadioButton radio = new AppCompatRadioButton(getContext());
                radio.setId(nextId());
                radio.setText(option.getLabel());
                radio.setTextSize(15);
                CompoundButtonCompat.setButtonTintList(radio, optionTint);
                radio.setChecked(mPoll.isMine(option.getPosition()));
                radio.setTag(option.getPosition());
                group.addView(radio);
            }
            group.setOnCheckedChangeListener((radioGroup, checkedId) -> {
                mSelected.clear();
                View checked = radioGroup.findViewById(checkedId);
                if (checked != null) {
                    mSelected.add((Integer) checked.getTag());
                }
            });
            // 初始勾选也要同步进 mSelected
            mSelected.clear();
            if (mPoll != null && mPoll.getMine() != null) {
                mSelected.addAll(mPoll.getMine());
            }
            mOptionsContainer.addView(group);
        } else {
            for (Poll.Option option : options) {
                AppCompatCheckBox check = new AppCompatCheckBox(getContext());
                check.setText(option.getLabel());
                check.setTextSize(15);
                CompoundButtonCompat.setButtonTintList(check, optionTint);
                check.setChecked(mPoll.isMine(option.getPosition()));
                final int position = option.getPosition();
                check.setOnCheckedChangeListener((compound, checked) -> {
                    if (checked) {
                        if (mSelected.size() >= mPoll.getMaxChoices()) {
                            ((CheckBox) compound).setChecked(false);
                            if (mCallback != null) {
                                mCallback.onSelectTooMany(mPoll.getMaxChoices());
                            }
                            return;
                        }
                        if (!mSelected.contains(position)) {
                            mSelected.add(position);
                        }
                    } else {
                        mSelected.remove(Integer.valueOf(position));
                    }
                });
                mOptionsContainer.addView(check);
            }
        }
    }

    /** 结果态：一行标签 + 进度条 + 票数/百分比 */
    private View createResultRow(Poll.Option option) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(4);
        row.setPadding(0, pad, 0, pad);

        TextView label = new TextView(getContext());
        String mark = mPoll.isMine(option.getPosition()) ? "✓ " : "";
        label.setText(mark + option.getLabel());
        label.setTextSize(15);
        label.setTextColor(getResources().getColor(R.color.major));
        row.addView(label);

        LinearLayout bar = new LinearLayout(getContext());
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(10)));
        bar.setBackgroundResource(R.drawable.poll_bar_bg);

        int percent = clampPercent(option.getPercent());
        View fill = new View(getContext());
        fill.setBackgroundResource(R.drawable.poll_bar_fill);
        fill.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, percent));
        bar.addView(fill);

        View rest = new View(getContext());
        rest.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, 100 - percent)));
        bar.addView(rest);
        row.addView(bar);

        TextView tally = new TextView(getContext());
        tally.setText(option.getVotes() + " 票 · " + option.formatPercent() + "%");
        tally.setTextSize(12);
        tally.setTextColor(getResources().getColor(R.color.assist));
        row.addView(tally);

        return row;
    }

    private int clampPercent(double value) {
        if (value <= 0) {
            return 0;
        }
        if (value >= 100) {
            return 100;
        }
        return (int) Math.round(value);
    }

    private void renderNote() {
        List<String> notes = new ArrayList<>();
        if (mShowingResults && !mPoll.isSingleChoice()) {
            notes.add(getResources().getString(R.string.poll_multi_note));
        }
        if (!mPoll.isShowResults()) {
            notes.add(getResources().getString(mPoll.isResultsAfterClose()
                    ? R.string.poll_results_after_close : R.string.poll_results_after_vote));
        }
        if (!mPoll.isRevote() && !mPoll.isClosed()) {
            notes.add(getResources().getString(R.string.poll_no_change_hint));
        }
        if (mPoll.isReadOnly()) {
            notes.add(getResources().getString(R.string.poll_read_only));
        }
        if (notes.isEmpty()) {
            mNoteView.setVisibility(View.GONE);
        } else {
            mNoteView.setVisibility(View.VISIBLE);
            mNoteView.setText(TextUtils.join("\n", notes));
        }
    }

    private void renderActions() {
        mActionsContainer.removeAllViews();

        if (!mPoll.isLoggedIn() && !mPoll.isClosed()) {
            mActionsContainer.addView(primaryButton(
                    getResources().getString(R.string.poll_login_to_vote),
                    v -> {
                        if (mCallback != null) {
                            mCallback.onRequireLogin();
                        }
                    }));
            return;
        }

        if (!mShowingResults && mPoll.canChangeVote()) {
            String text = mPoll.hasVoted()
                    ? getResources().getString(R.string.poll_save_change)
                    : getResources().getString(R.string.poll_vote);
            mActionsContainer.addView(primaryButton(text, v -> submitVote()));
        }

        if (mPoll.canBackToVote(mShowingResults)) {
            String text = mPoll.hasVoted()
                    ? getResources().getString(R.string.poll_modify_vote)
                    : getResources().getString(R.string.poll_join_vote);
            mActionsContainer.addView(secondaryButton(text, v -> {
                mShowingResults = false;
                render();
            }));
        }

        if (mPoll.canViewResults(mShowingResults)) {
            mActionsContainer.addView(secondaryButton(
                    getResources().getString(R.string.poll_view_results), v -> {
                        mShowingResults = true;
                        render();
                    }));
        }

        if (mPoll.canWithdraw()) {
            mActionsContainer.addView(secondaryButton(
                    getResources().getString(R.string.poll_withdraw), v -> {
                        if (mCallback != null) {
                            mCallback.onVote(new ArrayList<>(), mPoll.getRevision());
                        }
                    }));
        }
    }

    private void submitVote() {
        if (mSelected.isEmpty()) {
            if (mCallback != null) {
                mCallback.onSelectNone();
            }
            return;
        }
        if (mSelected.size() > mPoll.getMaxChoices()) {
            if (mCallback != null) {
                mCallback.onSelectTooMany(mPoll.getMaxChoices());
            }
            return;
        }
        if (mCallback != null) {
            mCallback.onVote(new ArrayList<>(mSelected), mPoll.getRevision());
        }
    }

    private Button primaryButton(String text, OnClickListener listener) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setTextSize(13);
        button.setTextColor(getResources().getColor(R.color.white));
        button.setBackgroundResource(R.drawable.blue_button);
        // Button 默认 minHeight≈48dp、minWidth≈64dp，投票区按钮用紧凑尺寸即可
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private Button secondaryButton(String text, OnClickListener listener) {
        Button button = primaryButton(text, listener);
        button.setBackgroundResource(R.drawable.button);
        button.setTextColor(getResources().getColor(R.color.main));
        return button;
    }

    private int nextId() {
        return 0x7F000000 + (mIdSeed++ & 0x00FFFFFF);
    }

    private int mIdSeed = 0;


    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
