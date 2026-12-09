package org.mazhuang.guanggoo.notifications;

import android.content.Context;
import androidx.recyclerview.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import org.mazhuang.guanggoo.R;
import org.mazhuang.guanggoo.base.FragmentCallBack;
import org.mazhuang.guanggoo.data.entity.Notification;
import org.mazhuang.guanggoo.util.GlideUtil;
import org.mazhuang.guanggoo.util.MyHtmlHttpImageGetter;
import org.sufficientlysecure.htmltextview.HtmlTextView;

import java.util.List;

import butterknife.BindView;
import butterknife.ButterKnife;
import butterknife.OnClick;

/**
 * @author mazhuang
 * @date 2018/8/19
 */
public class NotificationsAdapter extends RecyclerView.Adapter<NotificationsAdapter.ViewHolder> {

    private List<Notification> mData;
    private final FragmentCallBack mListener;

    public NotificationsAdapter(FragmentCallBack listener) {
        mListener = listener;
    }

    public void setData(List<Notification> data) {
        if (mData != data) {
            mData = data;
            notifyDataSetChanged();
        }
    }

    public void addData(List<Notification> data) {
        mData.addAll(data);
        notifyDataSetChanged();
    }

    public boolean isFilled() {
        return (mData != null && mData.size() > 0);
    }

    @Override
    public int getItemViewType(int position) {
        return mData.get(position).getType();
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification_list, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        Context context = holder.mTitleTextView.getContext();
        Notification item = mData.get(position);
        holder.mItem = item;

        holder.mTitleTextView.setText(item.getTitle() != null ? item.getTitle() : "");

        // 「收藏了你的主题」等类型没有正文，隐藏 content 控件，避免留下一段空白。
        boolean hasContent = item.getContent() != null && !item.getContent().isEmpty();
        holder.mContentTextView.setVisibility(hasContent ? View.VISIBLE : View.GONE);
        if (hasContent) {
            MyHtmlHttpImageGetter imageGetter = new MyHtmlHttpImageGetter(holder.mContentTextView);
            imageGetter.enableCompressImage(true, 30);
            holder.mContentTextView.setHtml(item.getContent(), imageGetter);
        }

        switch (item.getType()) {
            case Notification.TYPE_MENTIONED:
                holder.mTypeTextView.setText(context.getString(R.string.mentioned_you));
                break;
            case Notification.TYPE_FAVORITED:
                holder.mTypeTextView.setText(context.getString(R.string.favorited_your_topic));
                break;
            case Notification.TYPE_SYSTEM:
                holder.mTypeTextView.setText(context.getString(R.string.system_notification));
                break;
            case Notification.TYPE_REPLY:
            default:
                holder.mTypeTextView.setText(context.getString(R.string.reply_you));
                break;
        }

        if (item.getUser() != null) {
            holder.mAuthorTextView.setText(item.getUser().getUsername());
            GlideUtil.loadImage(holder.mAvatarImageView, item.getUser().getAvatar());
        } else {
            // 系统提醒等无用户条目：清空作者与头像，避免 ViewHolder 复用时
            // 残留上一条消息的头像（onBind 不重置 ImageView 会沿用旧图）。
            holder.mAuthorTextView.setText("");
            GlideUtil.clearImage(holder.mAvatarImageView);
        }

        holder.mTimeTextView.setText(item.getTime() != null ? item.getTime() : "");
    }

    @Override
    public int getItemCount() {
        return (mData == null) ? 0 : mData.size();
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        @BindView(R.id.avatar) ImageView mAvatarImageView;
        @BindView(R.id.author) TextView mAuthorTextView;
        @BindView(R.id.content) HtmlTextView mContentTextView;
        @BindView(R.id.type) TextView mTypeTextView;
        @BindView(R.id.time) TextView mTimeTextView;
        @BindView(R.id.title) TextView mTitleTextView;

        public Notification mItem;

        public ViewHolder(View root) {
            super(root);
            ButterKnife.bind(this, root);
        }

        @OnClick({R.id.title, R.id.avatar, R.id.author})
        public void onClick(View v) {
            if (mListener == null) {
                return;
            }

            switch (v.getId()) {
                case R.id.author:
                case R.id.avatar:
                    if (mItem.getUser() != null) {
                        mListener.openPage(mItem.getUser().getUrl(), null);
                    }
                    break;

                case R.id.title:
                    // 主题类消息跳转到对应帖子；系统提醒不跳转（后台管理功能，不宜在 App 内打开）。
                    if (mItem.getType() == Notification.TYPE_SYSTEM) {
                        break;
                    }
                    String url = mItem.getTitleUrl();
                    if (url == null && mItem.getTopic() != null) {
                        url = mItem.getTopic().getUrl();
                    }
                    if (url != null) {
                        mListener.openPage(url, mItem.getTitle());
                    }
                    break;

                default:
                    break;
            }
        }
    }
}
