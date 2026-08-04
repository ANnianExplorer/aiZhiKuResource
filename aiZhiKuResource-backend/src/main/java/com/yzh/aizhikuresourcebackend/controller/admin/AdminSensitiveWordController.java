package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.sensitive.*;
import com.yzh.aizhikuresourcebackend.domain.entity.SensitiveWord;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.SensitiveWordService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 敏感词管理接口
 *
 * @author yzh
 * @since 2026/8/4 16:29
 */
@RestController
@RequestMapping("/admin/sensitive-word")
public class AdminSensitiveWordController {

    @Resource
    private SensitiveWordService sensitiveWordService;

    /**
     * 获取启用词表（status=1 且未删除）
     */
    @GetMapping("/actives")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<String>> listActiveWord() {
        return ResultUtils.success(sensitiveWordService.listActiveWords());
    }

    /**
     * 获取分页列表
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<SensitiveWord>> listPage(@RequestBody QuerySensitiveWordRequest request) {
        ThrowUtils.throwIf(request== null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(sensitiveWordService.listPageWords(request));
    }

    /**
     * 添加
     */
    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> add(@RequestBody AddSensitiveWordRequest request) {
        ThrowUtils.throwIf(request== null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        sensitiveWordService.addWord(request.getWord(), request.getStrategy());
        return ResultUtils.success(true);
    }
    /**
     * 修改
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> update(@RequestBody UpdateSensitiveWordRequest request) {
        ThrowUtils.throwIf(request== null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        sensitiveWordService.updateWordStrategy(request.getId(), request.getWord(), request.getStrategy());
        return ResultUtils.success(true);
    }

    /**
     * 禁用 / 启用
     */
    @PostMapping("/update/status")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateStatus(@RequestBody StatusSensitiveWordRequest request) {
        ThrowUtils.throwIf(request== null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        sensitiveWordService.updateWordStatus(request.getId(), request.getStatus());
        return ResultUtils.success(true);
    }

    /**
     * 删除
     */
    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> delete(@RequestBody DeleteSensitiveWordRequest request) {
        ThrowUtils.throwIf(request== null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        sensitiveWordService.deleteWord(request.getId());
        return ResultUtils.success(true);
    }
}