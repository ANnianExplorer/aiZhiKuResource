package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder.FavoriteFolderVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.FavoriteFolderService;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 收藏夹管理接口（用户端）
 *
 * @author yzh
 * @since 2026/6/24
 */
@RestController
@RequestMapping("/favorite/folder")
public class FavoriteFolderController {

    @Resource
    private FavoriteFolderService favoriteFolderService;

    /**
     * 获取当前用户的收藏夹列表
     */
    @PostMapping("/list")
    public BaseResponse<List<FavoriteFolderVO>> listFolders() {
        Long userId = UserContext.getUserId();
        List<FavoriteFolderVO> list = favoriteFolderService.listFolders(userId);
        return ResultUtils.success(list);
    }

    /**
     * 新增收藏夹
     */
    @PostMapping("/add")
    public BaseResponse<FavoriteFolderVO> addFolder(@RequestBody FolderAddRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        FavoriteFolderVO vo = favoriteFolderService.addFolder(userId, request);
        return ResultUtils.success(vo);
    }

    /**
     * 编辑收藏夹
     */
    @PostMapping("/edit")
    public BaseResponse<Boolean> updateFolder(@RequestBody FolderUpdateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        favoriteFolderService.updateFolder(userId, request.getId(), request);
        return ResultUtils.success(true);
    }

    /**
     * 删除收藏夹
     */
    @PostMapping("/delete/{id}")
    public BaseResponse<Boolean> deleteFolder(@PathVariable Long id) {
        Long userId = UserContext.getUserId();
        FolderDeleteRequest request = new FolderDeleteRequest();
        request.setId(id);
        favoriteFolderService.deleteFolder(userId, request);
        return ResultUtils.success(true);
    }
}
