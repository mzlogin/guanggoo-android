package org.mazhuang.guanggoo.about;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.Nullable;
import mehdi.sakout.aboutpage.AboutPage;
import mehdi.sakout.aboutpage.Element;
import org.mazhuang.guanggoo.R;
import org.mazhuang.guanggoo.base.BaseFragment;
import org.mazhuang.guanggoo.update.UpdateManager;
import org.mazhuang.guanggoo.util.ConstantUtil;
import org.mazhuang.guanggoo.util.ShareUtil;
import org.mazhuang.guanggoo.util.VersionUtil;
import org.mazhuang.guanggoo.util.IntentUtil;

/**
 *
 * @author mazhuang
 * @date 2017/10/6
 */

public class AboutFragment extends BaseFragment {

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {

        Element checkUpdateElement = menuElement(R.string.check_updates, R.drawable.ic_update)
                .setOnClickListener(v -> checkUpdate());

        Element qrcodeElement = menuElement(R.string.feedback, R.drawable.ic_feedback)
                .setOnClickListener(v -> mListener.openPage(ConstantUtil.FEEDBACK_URL, getString(R.string.feedback)));

        Element shareElement = menuElement(R.string.share_to_friend, R.drawable.ic_menu_share)
                .setOnClickListener(v -> {
                    if (getActivity() != null) {
                        ShareUtil.shareLink(getActivity(), ConstantUtil.APP_HOME_PAGE);
                    }
                });

        Element policyElement = menuElement(R.string.privacy_and_policy, R.drawable.ic_policy)
                .setOnClickListener(v -> IntentUtil.openUrl(getContext(), ConstantUtil.PRIVACY_URL));

        // 不用 addGitHub()：它生成的 Element 未指定夜间 tint，库会取主题 accent（本项目是白色），
        // 白底白图标看不清。这里自建同款条目并指定深色夜间 tint。
        Element sourceCodeElement = menuElement(R.string.source_code,
                mehdi.sakout.aboutpage.R.drawable.about_icon_github)
                .setIconTint(mehdi.sakout.aboutpage.R.color.about_github_color)
                .setOnClickListener(v -> IntentUtil.openUrl(getContext(),
                        "https://github.com/" + getString(R.string.source_code_address)));

        return new AboutPage(getActivity())
                .isRTL(false)
                .setImage(R.drawable.guanggoo_new)
                .setDescription(getString(R.string.app_description, VersionUtil.getVersion(getContext())))
                .addItem(checkUpdateElement)
                .addItem(qrcodeElement)
                .addItem(shareElement)
                .addItem(policyElement)
                .addItem(sourceCodeElement)
                .create();
    }

    /**
     * AboutPage 库在夜间模式会把未指定 nightTint 的图标染成主题 accent（本项目为白色），
     * 而页面已固定浅色，导致白底白图标。所有菜单项统一指定深色 tint。
     */
    private Element menuElement(int titleRes, int iconRes) {
        return new Element()
                .setTitle(getString(titleRes))
                .setIconDrawable(iconRes)
                .setIconNightTint(R.color.major);
    }

    private void checkUpdate() {
        if (getActivity() != null) {
            UpdateManager.getInstance().checkManually(getActivity());
        }
    }

    @Override
    public String getTitle() {
        if (!TextUtils.isEmpty(mTitle)) {
            return mTitle;
        } else {
            return getString(R.string.about);
        }
    }
}
