package org.mazhuang.guanggoo.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Test;
import org.mazhuang.guanggoo.data.entity.FavoriteResponse;

/**
 * 收藏功能与网站契约同步后的回归测试。
 * 所有用例均使用本地 HTML / JSON fixture，不访问网络。
 */
public class FavoriteSyncTest {

    private static final String FAVORITED_LINK =
            "<a href='/unfavorite?topic_id=1' class='J_topicFavorite' data-type='unfavorite'>取消收藏</a>";
    private static final String NOT_FAVORITED_LINK =
            "<a href='/favorite?topic_id=1' class='J_topicFavorite' data-type='favorite'>加入收藏</a>";

    @Test
    public void parseFavoriteState() {
        assertTrue(GetTopicDetailTask.parseFavorite(Jsoup.parse(FAVORITED_LINK)).isFavorite());
        assertFalse(GetTopicDetailTask.parseFavorite(Jsoup.parse(NOT_FAVORITED_LINK)).isFavorite());
    }

    @Test
    public void missingFavoriteNodeDefaultsToNotFavorited() {
        // 登录页等异常页面没有收藏按钮，不能被误判为「已收藏」
        Document doc = Jsoup.parse("<html><body><div class='login-form'></div></body></html>");
        assertFalse(GetTopicDetailTask.parseFavorite(doc).isFavorite());
    }

    @Test
    public void emptyDataTypeDefaultsToNotFavorited() {
        Document doc = Jsoup.parse("<a class='J_topicFavorite'></a>");
        assertFalse(GetTopicDetailTask.parseFavorite(doc).isFavorite());
    }

    @Test
    public void parseFavoriteResponseJson() {
        String body = "{\"success\":1,\"message\":\"cancel_favorite_success\","
                + "\"favorited\":false,\"count\":0}";
        FavoriteResponse response = new Gson().fromJson(body, FavoriteResponse.class);

        assertEquals(1, response.getSuccess());
        assertEquals("cancel_favorite_success", response.getMessage());
        assertFalse(response.isFavorited());
        assertEquals(0, response.getCount());
    }

    @Test
    public void mapServerMessagesToUserText() {
        assertEquals("不能收藏自己的主题", FavouriteTask.messageFor("can_not_favorite_your_topic"));
        assertEquals("请先登录再进行收藏", FavouriteTask.messageFor("user_not_login"));
        assertEquals("之前已经收藏过了", FavouriteTask.messageFor("already_favorited"));
        assertEquals("操作失败，请稍后重试", FavouriteTask.messageFor(null));
    }
}
