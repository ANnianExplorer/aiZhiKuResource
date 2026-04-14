package com.yzh.aizhikuresourcebackend.manager;

import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.io.File;

/**
 * 通用的文件管理类
 * 该服务提供一个上传图片并返回图片解析信息的方法
 * // todo 待完善 后续添加其他文件上传、下载、解析等功能，比如pdf、word、markdown，会用到一个解析框架 如Apache Tika等
 * @author yzh
 * @since 2026/4/14
 **/
@Service
@Slf4j
public class FileManager {

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private CosManager cosManager;



}
