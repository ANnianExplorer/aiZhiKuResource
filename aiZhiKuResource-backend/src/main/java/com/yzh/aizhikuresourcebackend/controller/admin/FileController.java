package com.yzh.aizhikuresourcebackend.controller.admin;

import cn.hutool.http.HttpResponse;
import com.qcloud.cos.model.COSObject;
import com.qcloud.cos.model.COSObjectInputStream;
import com.qcloud.cos.utils.IOUtils;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;

/**
 * 测试文件上传和下载
 *
 * @author yzh
 * @since 2026/4/14
 **/
@RestController
@RequestMapping("/testFile")
@Slf4j
public class FileController {

    @Resource
    private CosManager cosManager;

    @PostMapping("/test/upload")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    // @RequestPart 表示接收的是 multipart/form-data 数据，且参数名为 file，如果不加 @RequestPart，则表示接收的是 JSON 数据
    public BaseResponse<String> upload(@RequestPart("file") MultipartFile multipartFile) {
        // 1. 获取文件信息
        String originalFilename = multipartFile.getOriginalFilename();// 文件名
        String filePath = String.format("/test/%s", originalFilename);// 定义文件路径

        // 2. 上传文件
        File file = null;
        try {
            // 3. 创建临时文件，将MultipartFile 转为 File
            file = File.createTempFile(filePath, null);
            multipartFile.transferTo(file);
            // 4. 模拟上传文件到云存储，实际项目中应该调用
            // 就把路径作为key
            cosManager.putObject(filePath, file);
            return ResultUtils.success(filePath);
        } catch (Exception e) {
            log.error("上传文件失败，filePath = {}", filePath, e);
            throw  new BusinessException(ErrorCode.SYSTEM_ERROR, "上传文件失败");
        } finally {
            if (file != null) {
                boolean delete = file.delete();
                if (!delete) {
                    log.error("删除临时文件失败，filePath = {}", filePath);
                }
            }
        }
    }

    @PostMapping("/test/download")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public void download(@RequestParam("filePath") String filePath, HttpServletResponse response) {

        /**
         * 这里为什么用void就可以？
         * 因为下载文件是通过 HttpServletResponse 输出流来实现的，而不是通过返回值来实现的，
         * 所以方法的返回值类型可以是 void。HttpServletResponse 提供了一个输出流，
         * 可以将文件内容写入到这个输出流中，然后通过设置响应头告诉浏览器这是一个文件下载，
         * 浏览器就会自动弹出下载框，让用户选择保存位置。
         * 所以这个是使用了servlet的方式实现文件下载的。
         * servlet 是一种用于处理 HTTP 请求和响应的 Java API，它提供了一个 HttpServletResponse 对象，
         * 可以通过这个对象来设置响应头和输出流，从而实现文件下载的功能。
         **/

        COSObjectInputStream objectContent = null; // 声明出来，用于关闭输入流，避免内存泄漏
        try {
            // 从云存储获取文件对象
            COSObject cosObj = cosManager.getObject(filePath);
            if (cosObj == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文件不存在");
            }
            // 获取文件内容
            objectContent = cosObj.getObjectContent();
            // 创建响应流，将文件内容写入响应流中
            byte[] bytes =IOUtils.toByteArray(objectContent);

            // 设置响应头，告诉浏览器这是一个文件下载
            // 设置响应头
            response.setContentType("application/octet-stream;charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename=" + filePath);

            // 输出文件内容，写入响应流中
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush(); // 刷新缓冲区，确保数据被写入

        } catch (IOException e) {
            log.error("下载文件失败，filePath = {}", filePath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "下载文件失败");
        } finally {
            if (objectContent != null) {
                try {
                    objectContent.close();
                } catch (IOException e) {
                    log.error("关闭输入流失败，filePath = {}", filePath, e);
                }
            }
        }
    }
}
