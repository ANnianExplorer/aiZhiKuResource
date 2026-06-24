package com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder;

import lombok.Data;

import java.io.Serializable;

/**
 * 点赞用户信息VO
 *
 * @author yzh
 * @since 2026/6/24
 **/
@Data
public class LikerInfoFromUser implements Serializable {

    private String userName;

    private String userAvatar;


    private static final long serialVersionUID = 1L;
}
