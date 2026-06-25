package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.yzh.aizhikuresourcebackend.domain.enums.InteractionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder.FavoriteFolderVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.FavoriteFolderMapper;
import com.yzh.aizhikuresourcebackend.service.FavoriteFolderService;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【favorite_folder(收藏夹表)】的数据库操作Service实现
 * @createDate 2026-06-23 15:45:42
 */
@Service
@Slf4j
public class FavoriteFolderServiceImpl extends ServiceImpl<FavoriteFolderMapper, FavoriteFolder> implements FavoriteFolderService {

    @Resource
    @Lazy
    private ResourceInteractionService resourceInteractionService;

    /**
     * 收藏夹列表 — 用户端
     * @param userId 用户ID
     * @return 收藏夹列表
     */
    @Override
    public List<FavoriteFolderVO> listFolders(Long userId) {
        List<FavoriteFolder> folders = this.list(new LambdaQueryWrapper<FavoriteFolder>()
                .eq(FavoriteFolder::getUserId, userId)
                .orderByDesc(FavoriteFolder::getIsDefault)
                .orderByDesc(FavoriteFolder::getSortOrder)
                .orderByAsc(FavoriteFolder::getCreateTime)
        );
        return folders.stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 新增收藏夹
     * @param userId 用户ID
     * @param request 收藏夹新增请求参数
     * @return 新增的收藏夹信息
     */
    @Override
    public FavoriteFolderVO addFolder(Long userId, FolderAddRequest request) {

        // 1. 构建查询条件，检查用户是否已经有默认收藏夹
        LambdaQueryWrapper<FavoriteFolder> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(FavoriteFolder::getUserId, userId)
                .eq(FavoriteFolder::getIsDefault, 1);
        FavoriteFolder defaultFolder = this.getOne(queryWrapper);

        FavoriteFolder folder = new FavoriteFolder();
        BeanUtils.copyProperties(request, folder);
        folder.setUserId(userId);
        folder.setResourceCount(0);
        folder.setSortOrder(0);
        // 2. 如果没有默认收藏夹，则创建一个默认收藏夹
        if (defaultFolder == null) {
            folder.setIsDefault(1);
        } else {
            folder.setIsDefault(0);
        }
        try {
            this.save(folder);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "收藏夹名称已存在");
        }
        return toVO(folder);
    }

    /**
     * 编辑收藏夹
     * @param userId 用户ID
     * @param folderId 收藏夹ID
     * @param request 收藏夹更新请求参数
     */
    @Override
    @Transactional
    public void updateFolder(Long userId, Long folderId, FolderUpdateRequest request) {
        FavoriteFolder folder = this.getById(folderId);
        if (folder == null || !folder.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权操作该收藏夹");
        }
        BeanUtils.copyProperties(request, folder);
        folder.setUpdateTime(new Date());
        boolean b = this.updateById(folder);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新收藏夹失败");
    }

    /**
     * 删除收藏夹  将该收藏夹的收藏记录迁移到默认收藏夹，然后删除收藏夹
     *
     * @param userId 用户ID
     * @param request 删除收藏夹请求参数
     */
    @Override
    @Transactional
    public void deleteFolder(Long userId, FolderDeleteRequest request) {
        Long folderId = request.getId();
        FavoriteFolder folder = this.getById(folderId);
        if (folder == null || !folder.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权操作该收藏夹");
        }
        if (folder.getIsDefault() == 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "默认收藏夹不能删除");
        }

        // 先统计要迁移的数量（迁移后 folderId 会变，必须先 count）
        Long defaultFolderId = ensureDefaultFolder(userId);
        long movedCount = resourceInteractionService.count(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getUserId, userId)
                .eq(ResourceInteraction::getFolderId, folderId)
                .eq(ResourceInteraction::getInteractionType, InteractionTypeEnum.FAVORITE.getValue())
        );

        // 迁移关联的收藏记录到默认收藏夹
        if (movedCount > 0) {
            resourceInteractionService.lambdaUpdate()
                    .eq(ResourceInteraction::getUserId, userId)
                    .eq(ResourceInteraction::getFolderId, folderId)
                    .eq(ResourceInteraction::getInteractionType, InteractionTypeEnum.FAVORITE.getValue())
                    .set(ResourceInteraction::getFolderId, defaultFolderId)
                    .update();

            // 更新默认收藏夹的资源计数
            this.lambdaUpdate()
                    .eq(FavoriteFolder::getId, defaultFolderId)
                    .setSql("resourceCount = resourceCount + " + movedCount)
                    .update();
        }

        // 逻辑删除收藏夹
        boolean removed = this.removeById(folderId);
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "删除收藏夹失败");
    }

    /**
     * 确保用户有默认收藏夹，没有则创建
     */
    private Long ensureDefaultFolder(Long userId) {
        FavoriteFolder defaultFolder = this.getOne(new LambdaQueryWrapper<FavoriteFolder>()
                .eq(FavoriteFolder::getUserId, userId)
                .eq(FavoriteFolder::getIsDefault, 1)
        );
        if (defaultFolder != null) {
            return defaultFolder.getId();
        }
        // 创建默认收藏夹
        FavoriteFolder folder = new FavoriteFolder();
        folder.setUserId(userId);
        folder.setName("默认收藏夹");
        folder.setIsDefault(1);
        folder.setIsPrivate(1);
        folder.setResourceCount(0);
        folder.setSortOrder(0);
        try {
            this.save(folder);
        } catch (DuplicateKeyException e) {
            // 并发场景：重新查询
            return this.getOne(new LambdaQueryWrapper<FavoriteFolder>()
                    .eq(FavoriteFolder::getUserId, userId)
                    .eq(FavoriteFolder::getIsDefault, 1)
            ).getId();
        }
        return folder.getId();
    }

    /**
     * 转换为VO
     */
    private FavoriteFolderVO toVO(FavoriteFolder folder) {
        FavoriteFolderVO vo = new FavoriteFolderVO();
        vo.setId(folder.getId());
        vo.setName(folder.getName());
        vo.setDescription(folder.getDescription());
        vo.setCoverImage(folder.getCoverImage());
        vo.setIsDefault(folder.getIsDefault());
        vo.setResourceCount(folder.getResourceCount());
        vo.setSortOrder(folder.getSortOrder());
        vo.setIsPrivate(folder.getIsPrivate());
        vo.setCreateTime(folder.getCreateTime());
        return vo;
    }
}
