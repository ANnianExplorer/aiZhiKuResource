package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.dto.picture.PictureUploadRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import org.springframework.web.multipart.MultipartFile;

/**
* @author yzh
* @description 针对表【picture(图片)】的数据库操作Service
* @createDate 2026-04-14 14:50:39
*/
public interface PictureService extends IService<Picture> {
    /**
     * 上传图片
     *
     * @param multipartFile   文件
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser  当前登录用户
     * @return 图片信息
     */
    PictureVO uploadPicture(MultipartFile multipartFile,
                            PictureUploadRequest pictureUploadRequest,
                            User loginUser);
}
