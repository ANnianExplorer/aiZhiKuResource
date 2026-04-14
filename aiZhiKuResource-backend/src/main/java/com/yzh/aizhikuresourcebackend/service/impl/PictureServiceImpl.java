package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.PictureUploadRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.FileManager;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.mapper.PictureMapper;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Date;

/**
* @author yzh
* @description 针对表【picture(图片)】的数据库操作Service实现
* @createDate 2026-04-14 14:50:39
*/
@Service
public class PictureServiceImpl extends ServiceImpl<PictureMapper, Picture> implements PictureService{
    @Resource
    private UserService userService;

    @Resource
    private FileManager fileManager;

    /**
     * 上传图片
     *
     * @param multipartFile   文件
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser  当前登录用户
     * @return 图片信息
     */
    @Override
    public PictureVO uploadPicture(MultipartFile multipartFile, PictureUploadRequest pictureUploadRequest, User loginUser) {

        // 1. 用户是否登录
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        // 2. 判断是否是首次上传
        Long pictureId = null;
        if (pictureUploadRequest.getId() != null) {
            pictureId = pictureUploadRequest.getId();
        }
        if (pictureId != null) {
            // 说明是更新图片，先查询数据库，判断图片是否存在
            boolean exists = this.lambdaQuery()
                    .eq(Picture::getId, pictureId)
                    .exists();
            ThrowUtils.throwIf(!exists, ErrorCode.PARAMS_ERROR, "图片不存在");
        }
        // 3. 上传图片到COS
        String uploadPicPrefix = String.format("public/%s", loginUser.getId());
        UploadPictureResultParsing resultParsing = fileManager.uploadPicture(multipartFile, uploadPicPrefix);
        // 4. 保存图片信息到数据库
        Picture picture = getPicture(loginUser, resultParsing, pictureId);

        boolean save = this.saveOrUpdate(picture);
        ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "保存图片信息失败");

        return PictureVO.objToVo(picture);
    }


    /**
     * 获取图片信息
     * @param loginUser 当前登录用户
     * @param resultParsing 图片上传结果解析信息
     * @param pictureId 图片id
     * @return 图片信息
     */
    public Picture getPicture(User loginUser, UploadPictureResultParsing resultParsing, Long pictureId) {
        Picture picture = new Picture();
        // 不管是不是首次上传，都要保存图片的基本信息
        picture.setUrl(resultParsing.getUrl());
        picture.setName(resultParsing.getPicName());
        picture.setPicSize(resultParsing.getPicSize());
        picture.setPicWidth(resultParsing.getPicWidth());
        picture.setPicHeight(resultParsing.getPicHeight());
        picture.setPicScale(resultParsing.getPicScale());
        picture.setPicFormat(resultParsing.getPicFormat());

        // 添加用户信息
        picture.setUserId(loginUser.getId());

        // 5. 如果是更新
        if (pictureId != null) {
            // 要加入更多的字段信息
            picture.setId(pictureId);
            picture.setEditTime(new Date());
        }
        return picture;
    }
}




