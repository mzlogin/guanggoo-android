package org.mazhuang.guanggoo.topicdetail;

import com.vdurmont.emoji.EmojiParser;

import org.mazhuang.guanggoo.App;
import org.mazhuang.guanggoo.data.NetworkTaskScheduler;
import org.mazhuang.guanggoo.data.OnResponseListener;
import org.mazhuang.guanggoo.data.entity.Poll;
import org.mazhuang.guanggoo.data.entity.TopicDetail;
import org.mazhuang.guanggoo.data.entity.VoteCommentResponse;
import org.mazhuang.guanggoo.data.task.CommentTask;
import org.mazhuang.guanggoo.data.task.FavouriteTask;
import org.mazhuang.guanggoo.data.task.FollowUserTask;
import org.mazhuang.guanggoo.data.task.GetPollTask;
import org.mazhuang.guanggoo.data.task.GetTopicDetailTask;
import org.mazhuang.guanggoo.data.task.UploadImageTask;
import org.mazhuang.guanggoo.data.task.VoteCommentTask;
import org.mazhuang.guanggoo.data.task.VotePollTask;
import org.mazhuang.guanggoo.util.ConstantUtil;
import org.mazhuang.guanggoo.util.PrefsUtil;
import org.mazhuang.guanggoo.util.UrlUtil;

import java.io.InputStream;
import java.util.List;

/**
 *
 * @author mazhuang
 * @date 2017/9/17
 */

public class TopicDetailPresenter implements TopicDetailContract.Presenter {

    private TopicDetailContract.View mView;

    private boolean mCommentsDesc;

    public TopicDetailPresenter(TopicDetailContract.View view) {
        mView = view;
        mView.setPresenter(this);
        mCommentsDesc = PrefsUtil.getBoolean(App.getInstance(), ConstantUtil.KEY_COMMENTS_ORDER_DESC, false);
    }

    @Override
    public void getTopicDetail() {
        mView.startLoading();
        String url = mCommentsDesc ? getUrl() : UrlUtil.appendPage(getUrl(), 1);
        NetworkTaskScheduler.getInstance().execute(new GetTopicDetailTask(url, new OnResponseListener<TopicDetail>() {
            @Override
            public void onSucceed(TopicDetail data) {
                mView.stopLoading();
                mView.onGetTopicDetailSucceed(data);
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onGetTopicDetailFailed(msg);
            }
        }));
    }

    @Override
    public void getMoreComments(int page) {
        mView.startLoading();
        NetworkTaskScheduler.getInstance().execute(new GetTopicDetailTask(UrlUtil.appendPage(getUrl(), page), new OnResponseListener<TopicDetail>() {
            @Override
            public void onSucceed(TopicDetail data) {
                mView.stopLoading();
                mView.onGetMoreCommentsSucceed(data);
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onGetMoreCommentsFailed(msg);
            }
        }));
    }

    @Override
    public void comment(String content) {
        mView.startLoading();
        content = EmojiParser.parseToAliases(content);
        NetworkTaskScheduler.getInstance().execute(new CommentTask(getUrl(), content, new OnResponseListener<String>() {
            @Override
            public void onSucceed(String data) {
                mView.stopLoading();
                mView.onCommentSucceed();
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onCommentFailed(msg);
            }
        }));
    }

    @Override
    public void favorite() {
        String topicId = UrlUtil.getTid(getUrl());
        String favouriteUrl = ConstantUtil.FAVORITE_URL + "?topic_id=" + topicId;

        NetworkTaskScheduler.getInstance().execute(new FavouriteTask(favouriteUrl, new OnResponseListener<String>() {
            @Override
            public void onSucceed(String data) {
                mView.onFavoriteSucceed();
            }

            @Override
            public void onFailed(String msg) {
                mView.onFavoriteFail(msg);
            }
        }));
    }

    @Override
    public void unfavorite() {
        String topicId = UrlUtil.getTid(getUrl());
        String favouriteUrl = ConstantUtil.UN_FAVORITE_URL + "?topic_id=" + topicId;

        NetworkTaskScheduler.getInstance().execute(new FavouriteTask(favouriteUrl, new OnResponseListener<String>() {
            @Override
            public void onSucceed(String data) {
                mView.onUnfavoriteSucceed();
            }

            @Override
            public void onFailed(String msg) {
                mView.onUnfavoriteFailed(msg);
            }
        }));
    }

    @Override
    public void voteComment(String url, String voteValue, final OnResponseListener<VoteCommentResponse> listener) {
        mView.startLoading();
        NetworkTaskScheduler.getInstance().execute(new VoteCommentTask(url, voteValue, new OnResponseListener<VoteCommentResponse>() {
            @Override
            public void onSucceed(VoteCommentResponse response) {
                mView.stopLoading();
                listener.onSucceed(response);
                if (response.getSuccess() == 1 && response.isVoted() && !response.isChanged()) {
                    mView.onVoteCommentFailed("您已经点过赞了");
                }
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                listener.onFailed(msg);
                mView.onVoteCommentFailed(msg);
            }
        }));
    }

    private String getUrl() {
        return mView.getUrl().replaceAll("#reply\\d+", "");
    }

    @Override
    public void followUser(String username) {
        mView.startLoading();

        String url = String.format(ConstantUtil.FOLLOW_USER_BASE_URL, username);

        NetworkTaskScheduler.getInstance().execute(new FollowUserTask(url, new OnResponseListener<Boolean>() {
            @Override
            public void onSucceed(Boolean data) {
                mView.stopLoading();
                if (data) {
                    mView.onFollowUserSucceed();
                } else {
                    mView.onUnfollowUserSucceed();
                }
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onFollowUserFailed(msg);
            }
        }));
    }

    @Override
    public void unfollowUser(String username) {
        mView.startLoading();

        String url = String.format(ConstantUtil.FOLLOW_USER_BASE_URL, username);

        NetworkTaskScheduler.getInstance().execute(new FollowUserTask(url, new OnResponseListener<Boolean>() {
            @Override
            public void onSucceed(Boolean data) {
                mView.stopLoading();
                if (!data) {
                    mView.onUnfollowUserSucceed();
                } else {
                    mView.onFollowUserSucceed();
                }
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onUnfollowUserFailed(msg);
            }
        }));
    }

    @Override
    public void uploadImage(InputStream inputStream) {
        mView.startLoading();

        NetworkTaskScheduler.getInstance().execute(new UploadImageTask(inputStream, new OnResponseListener<String>() {
            @Override
            public void onSucceed(String url) {
                mView.stopLoading();
                mView.onUploadImageSucceed(url);
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onUploadImageFailed(msg);
            }
        }));
    }

    @Override
    public void getPoll(String pollId) {
        NetworkTaskScheduler.getInstance().execute(new GetPollTask(pollId, new OnResponseListener<Poll>() {
            @Override
            public void onSucceed(Poll data) {
                mView.onGetPollSucceed(data);
            }

            @Override
            public void onFailed(String msg) {
                mView.onGetPollFailed(msg);
            }
        }));
    }

    @Override
    public void votePoll(String pollId, final List<Integer> choices, int revision) {
        mView.startLoading();
        NetworkTaskScheduler.getInstance().execute(new VotePollTask(pollId, choices, revision, new OnResponseListener<Poll>() {
            @Override
            public void onSucceed(Poll data) {
                mView.stopLoading();
                mView.onVotePollSucceed(data);
            }

            @Override
            public void onFailed(String msg) {
                mView.stopLoading();
                mView.onVotePollFailed(msg);
            }
        }));
    }
}
