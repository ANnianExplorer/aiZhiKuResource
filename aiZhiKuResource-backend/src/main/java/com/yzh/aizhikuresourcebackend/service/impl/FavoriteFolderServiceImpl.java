package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder.FolderUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder.FavoriteFolderVO;
import com.yzh.aizhikuresourcebackend.mapper.FavoriteFolderMapper;
import com.yzh.aizhikuresourcebackend.service.FavoriteFolderService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
* @author yzh
* @description 针对表【favorite_folder(收藏夹表)】的数据库操作Service实现
* @createDate 2026-06-23 15:45:42
*/
@Service
public class FavoriteFolderServiceImpl extends ServiceImpl<FavoriteFolderMapper, FavoriteFolder> implements FavoriteFolderService{

    @Override
    public List<FavoriteFolderVO> listFolders(Long userId) {
        return List.of();
    }

    @Override
    public FavoriteFolderVO addFolder(Long userId, FolderAddRequest request) {
        return null;
    }

    @Override
    public void updateFolder(Long userId, Long folderId, FolderUpdateRequest request) {

    }

    @Override
    public void deleteFolder(Long userId, FolderDeleteRequest request) {

    }
}




