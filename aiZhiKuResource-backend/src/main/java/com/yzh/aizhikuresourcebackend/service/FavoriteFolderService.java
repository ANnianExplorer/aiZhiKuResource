package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder.FavoriteFolderVO;

import java.util.List;

/**
* @author yzh
* @description 针对表【favorite_folder(收藏夹表)】的数据库操作Service
* @createDate 2026-06-23 15:45:42
*/
public interface FavoriteFolderService extends IService<FavoriteFolder> {
    /**
     * 收藏夹列表 — 用户端
     * @param userId 用户ID
     * @return 收藏夹列表
     */
    List<FavoriteFolderVO> listFolders(Long userId);

    /**
     * 新增收藏夹
     * @param userId 用户ID
     * @param request 收藏夹新增请求参数
     * @return 新增的收藏夹信息
     */
    FavoriteFolderVO addFolder(Long userId, FolderAddRequest request);

    /**
     * 编辑收藏夹
     * @param userId 用户ID
     * @param folderId 收藏夹ID
     * @param request 收藏夹更新请求参数
     */
    void updateFolder(Long userId, Long folderId, FolderUpdateRequest request);

    /**
     * 删除收藏夹（迁移到默认收藏夹）
     * @param userId 用户ID
     * @param request 删除收藏夹请求参数
     */
    void deleteFolder(Long userId, FolderDeleteRequest request);
}
