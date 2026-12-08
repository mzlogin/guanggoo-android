package org.mazhuang.guanggoo.data.entity;

import org.mazhuang.guanggoo.data.task.BaseResponse;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 收藏 / 取消收藏接口的响应。
 *
 * @author mazhuang
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class FavoriteResponse extends BaseResponse {

    private boolean favorited;

    private int count;
}
