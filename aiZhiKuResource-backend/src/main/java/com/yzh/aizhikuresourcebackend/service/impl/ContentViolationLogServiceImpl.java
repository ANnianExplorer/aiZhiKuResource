package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.ai.audit.ContentSafetyScanExecutor;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationLogQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationActionEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationAppealStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationLogVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.ContentViolationAppealMapper;
import com.yzh.aizhikuresourcebackend.mapper.ContentViolationLogMapper;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【content_violation_log(Layer 0 内容安全违规日志)】的数据库操作Service实现
 * @createDate 2026-08-05 17:17:54
 */
@Service
@Slf4j
public class ContentViolationLogServiceImpl extends ServiceImpl<ContentViolationLogMapper, ContentViolationLog>
        implements ContentViolationLogService {

    @Resource
    private ContentSafetyScanExecutor contentSafetyScanExecutor;

    @Resource
    private UserService userService;

    @Resource
    private ResourceRouter resourceRouter;

    /**
     * 复核申请 Mapper（直接注入 Mapper 而非 Service——ContentViolationAppealServiceImpl 注入了本 Service，避免循环依赖）
     */
    @Resource
    private ContentViolationAppealMapper contentViolationAppealMapper;

    /**
     * IMS 内容审核（薄壳：imsEnabled 门控与熔断保护统一在 ContentSafetyScanExecutor.executeScan 内）
     *
     * @param targetType picture / video (document 后续再完善)
     * @param targetId   资源 ID
     * @param mediaUrls  待扫描的媒体 URL 列表（图片 URL 或视频封面/关键帧 URL）
     * @param scanType   扫描类型：image / video_cover / video_frame
     */
    @Override
    @Async("contentSafetyExecutor")
    public void scanAsync(String targetType, Long targetId, List<String> mediaUrls, String scanType) {
        if (mediaUrls == null || mediaUrls.isEmpty()) return;
        try {
            // 跨 Bean → @CircuitBreaker 代理生效；异常上抛至此（executeScan 不再配 fallback 吞异常）
            contentSafetyScanExecutor.executeScan(targetType, targetId, mediaUrls, scanType);
        } catch (Exception e) {
            // ⚠️ 2026-08-07 首次失败入队（payload 仅 type:id:scanType，URL 由补扫时现场重建——预签名不过期）；
            // 重试管理（计数/上限/丢弃）在 ContentSafetyRetryScheduler，此处只负责"别丢任务"
            log.warn("[Layer0] IMS 扫描失败，已入补扫队列: {}#{}, scanType={}, err={}",
                    targetType, targetId, scanType, e.getMessage());
            contentSafetyScanExecutor.enqueueRetry(targetType, targetId, scanType);
        }
    }

    /**
     * 构建管理端分页查询条件（多条件过滤，对齐 AiAuditRecordServiceImpl.getQueryWrapper 模式）
     *
     * <p>筛选字段与 DTO 对应：targetType / targetId / userId / scanType / riskLevel / handledAction /
     * restored（依据 restoredAt 是否为空）/ 创建时间范围。排序白名单仅 createTime / updateTime。
     */
    @Override
    public LambdaQueryWrapper<ContentViolationLog> getQueryWrapper(ContentViolationLogQueryRequest request) {
        LambdaQueryWrapper<ContentViolationLog> queryWrapper = new LambdaQueryWrapper<>();

        Long id = request.getId();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        Long userId = request.getUserId();
        String scanType = request.getScanType();
        String riskLevel = request.getRiskLevel();
        String handledAction = request.getHandledAction();
        Boolean restored = request.getRestored();
        String appealStatus = request.getAppealStatus();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), ContentViolationLog::getId, id);
        queryWrapper.eq(StrUtil.isNotBlank(targetType), ContentViolationLog::getTargetType, targetType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(targetId), ContentViolationLog::getTargetId, targetId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), ContentViolationLog::getUserId, userId);
        queryWrapper.eq(StrUtil.isNotBlank(scanType), ContentViolationLog::getScanType, scanType);
        queryWrapper.eq(StrUtil.isNotBlank(riskLevel), ContentViolationLog::getRiskLevel, riskLevel);
        queryWrapper.eq(StrUtil.isNotBlank(handledAction), ContentViolationLog::getHandledAction, handledAction);
        // 恢复状态过滤：已恢复 = restoredAt IS NOT NULL；未恢复 = restoredAt IS NULL
        if (Boolean.TRUE.equals(restored)) {
            queryWrapper.isNotNull(ContentViolationLog::getRestoredAt);
        } else if (Boolean.FALSE.equals(restored)) {
            queryWrapper.isNull(ContentViolationLog::getRestoredAt);
        }
        // ⚠️ 2026-08-07 复核申请状态过滤（用户端"我的违规"页）：EXISTS 关联 content_violation_appeal 最新申请
        // 跨表子查询无法 Lambda 化（exists 仅字符串 SQL 重载）；表列名驼峰（map-underscore-to-camel-case=false 约定）
        // status 值对齐 ContentViolationAppealStatusEnum
        if (StrUtil.isNotBlank(appealStatus)) {
            ThrowUtils.throwIf(ContentViolationAppealStatusEnum.getByValue(appealStatus) == null,
                    ErrorCode.PARAMS_ERROR, "非法复核申请状态");
            queryWrapper.exists("SELECT 1 FROM content_violation_appeal a WHERE a.isDelete = 0 "
                    + "AND a.targetType = content_violation_log.targetType "
                    + "AND a.targetId = content_violation_log.targetId "
                    + "AND a.status = {0}", appealStatus);
        }
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), ContentViolationLog::getCreateTime, startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), ContentViolationLog::getCreateTime, endTime);

        // 排序（白名单仅 createTime/updateTime，Lambda 分支避免字符串列名——LambdaQueryWrapper 的 orderBy 仅 SFunction 重载）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.CONTENT_VIOLATION_LOG__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            boolean isAsc = "ascend".equals(sortOrder);
            if ("updateTime".equals(sortField)) {
                queryWrapper.orderBy(true, isAsc, ContentViolationLog::getUpdateTime);
            } else {
                queryWrapper.orderBy(true, isAsc, ContentViolationLog::getCreateTime);
            }
        } else {
            // 兜底 createTime 降序：MySQL LIMIT 无 ORDER BY 不保证顺序，翻页可能重复/跳行（分页稳定性）
            queryWrapper.orderByDesc(ContentViolationLog::getCreateTime);
        }
        return queryWrapper;
    }

    /**
     * 管理端分页查询违规日志（新→旧，VO 不含 riskLabels 原始 JSON——已反序列化；userName 批量填充）
     */
    @Override
    public Page<ContentViolationLogVO> listByPage(ContentViolationLogQueryRequest request) {
        LambdaQueryWrapper<ContentViolationLog> wrapper = getQueryWrapper(request);
        Page<ContentViolationLog> page = page(new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
        Page<ContentViolationLogVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<ContentViolationLogVO> voList = page.getRecords().stream()
                .map(ContentViolationLogVO::objToVo)
                .collect(Collectors.toList());
        fillUserNames(voList);       // 资源属主用户名：1 次 IN 查询批量填充
        fillResourceInfo(voList);    // 资源标题/缩略图（违规内容识别，用户端"我的违规"页展示）
        fillAppealStatus(voList);    // 复核申请状态/备注（用户端"申请复核"按钮可用性与状态展示）
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量填充复核申请状态（取该资源最新一条申请）
     *
     * <p>违规页本身逐条调用 getResourceInfo（已有 N+1 模式），此处对齐该模式逐条查最新申请；
     * 无申请记录时保持 null（前端显示"申请复核"按钮）。
     */
    private void fillAppealStatus(List<ContentViolationLogVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        voList.forEach(vo -> {
            if (vo.getTargetType() == null || vo.getTargetId() == null) {
                return;
            }
            ContentViolationAppeal latest = contentViolationAppealMapper.selectOne(
                    new LambdaQueryWrapper<ContentViolationAppeal>()
                            .eq(ContentViolationAppeal::getTargetType, vo.getTargetType())
                            .eq(ContentViolationAppeal::getTargetId, vo.getTargetId())
                            .orderByDesc(ContentViolationAppeal::getId)
                            .last("LIMIT 1"));
            if (latest != null) {
                vo.setAppealStatus(latest.getStatus());
                vo.setAppealRemark(latest.getRemark());
            }
        });
    }

    /**
     * 违规日志详情（按 logId 精确查询——复核申请抽屉打开时按需加载，不随列表全量填充）
     *
     * @param logId 违规日志主键
     * @return VO（riskLabels 已反序列化 + 资源标题/缩略图已填充）
     */
    @Override
    public ContentViolationLogVO getDetail(Long logId) {
        ContentViolationLog log = getById(logId);
        ThrowUtils.throwIf(log == null, ErrorCode.NOT_FOUND_ERROR, "违规日志不存在");
        ContentViolationLogVO vo = ContentViolationLogVO.objToVo(log);
        // 单条填充资源信息（复用列表填充逻辑，避免重复实现）
        fillResourceInfo(List.of(vo));
        return vo;
    }

    /**
     * 批量填充违规资源信息（标题 + 缩略图访问 URL）
     *
     * <p>复用 ResourceRouter.getResourceInfo（缓存 + 布隆过滤，thumbnail 已按可见性路由为访问 URL）——
     * 违规资源处置语义为"审核不通过"（isDelete=0），可正常查得；查不到时保持 null（前端显示占位）。
     */
    private void fillResourceInfo(List<ContentViolationLogVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        voList.forEach(vo -> {
            if (vo.getTargetType() == null || vo.getTargetId() == null) {
                return;
            }
            ResourceInfo info = resourceRouter.getResourceInfo(vo.getTargetType(), vo.getTargetId());
            if (info != null) {
                vo.setResourceTitle(info.getTitle());
                vo.setResourceThumbnail(info.getThumbnail());
            }
        });
    }

    /**
     * 批量填充资源属主用户名（IN 查询 user 表，避免 N+1）
     *
     * @param voList 待填充的 VO 列表（userId 非空项）
     */
    private void fillUserNames(List<ContentViolationLogVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        Set<Long> userIds = voList.stream()
                .map(ContentViolationLogVO::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return;
        }
        Map<Long, String> nameMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUserName));
        voList.forEach(vo -> vo.setUserName(nameMap.get(vo.getUserId())));
    }

    /**
     * 恢复违规软删资源（误判恢复闭环）：
     * ① 校验记录存在、处置为 soft_delete、且未恢复过
     * ② 资源 isDelete 1→0（ResourceRouter 条件 UPDATE 防覆盖）
     * ③ 回填日志 restoredBy / restoredAt（事务内，任一步失败整体回滚）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restore(Long logId, Long adminUserId) {
        ContentViolationLog logRecord = getById(logId);
        ThrowUtils.throwIf(logRecord == null, ErrorCode.NOT_FOUND_ERROR, "违规日志不存在");
        // 仅"审核不通过"处置的记录恢复才有意义（review 级 notify_only 未标记资源，无需恢复）
        // ⚠️ 2026-08-07 处置语义变更：reject_mark（原 soft_delete 已回填，兼容历史值）
        ThrowUtils.throwIf(!ContentViolationActionEnum.REJECT_MARK.getValue().equals(logRecord.getHandledAction()),
                ErrorCode.OPERATION_ERROR, "该记录不是审核不通过处置（reject_mark），无需恢复");
        // 防重复恢复
        ThrowUtils.throwIf(logRecord.getRestoredAt() != null,
                ErrorCode.OPERATION_ERROR, "该记录已恢复过，请勿重复恢复");

        // 1. 恢复资源（reviewStatus REJECT → PASS）
        resourceRouter.restoreResource(logRecord.getTargetType(), logRecord.getTargetId());

        // 2. 回填日志恢复信息
        ContentViolationLog update = new ContentViolationLog();
        update.setId(logRecord.getId());
        update.setRestoredBy(adminUserId);
        update.setRestoredAt(new Date());
        updateById(update);

        log.info("[Layer0] 违规资源已恢复: logId={}, target={}#{}, admin={}",
                logId, logRecord.getTargetType(), logRecord.getTargetId(), adminUserId);
    }
}
