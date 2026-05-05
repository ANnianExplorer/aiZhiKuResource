package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.space.analyze.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.space.analyze.*;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.SpaceMapper;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.SpaceAnalyzeService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * @author yzh
 *
 * @createDate 2026-04-30 14:55:02
 */
@Service
@Slf4j
public class SpaceAnalyzeServiceImpl extends ServiceImpl<SpaceMapper, Space> implements SpaceAnalyzeService {

    @Resource
    private UserService userService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private PictureService pictureService;


    /**
     * 获取空间使用大小分析
     *
     * @param spaceUsageAnalyzeRequest 空间使用大小分析请求
     * @param loginUser 登录用户
     * @return 空间使用大小分析结果
     */
    @Override
    public SpaceUsageAnalyzeResponse getAnalyzeSpaceUsage(SpaceUsageAnalyzeRequest spaceUsageAnalyzeRequest, User loginUser) {
        SpaceUsageAnalyzeResponse spaceUsageAnalyzeResponse = new SpaceUsageAnalyzeResponse();
        // 1. 校验参数
        ThrowUtils.throwIf(spaceUsageAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);
        boolean queryAll = spaceUsageAnalyzeRequest.isQueryAll();
        boolean queryPublic = spaceUsageAnalyzeRequest.isQueryPublic();
        if (queryAll || queryPublic) {
            // 说明是全空间分析或者公共图库分析，只有管理员才能查询
            ThrowUtils.throwIf(!userService.isAdmin(loginUser), ErrorCode.NO_AUTH_ERROR, "只有管理员才能查询公共图库分析或者全空间分析");
            // 构建查询条件
            QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
            queryWrapper.select("picSize");// 只查询图片大小字段，减少数据传输
            if (queryPublic) {
                queryWrapper.isNull("spaceId");// 空间ID为null的图片是公共图片
                queryWrapper.eq("reviewStatus", 1);// 状态为1的图片是审核通过的图片
            }
            // 2. 查询数据
            // 注意：这里的查询可能会涉及到大量数据，如果图片数量非常多，可能会导致性能问题。
            // 这里的项目需求是只关注于picSize，所以通过selectObjs方法，只查询得到一个List<Object>，
            // 每个Object就是一个picSize的值，避免了查询出完整的Picture对象带来的性能开销。
            List<Object> pictureList =
                    pictureService.getBaseMapper().selectObjs(queryWrapper);
            // 3. 计算分析结果
            long usedSize = pictureList.stream()
                    .mapToLong(obj -> (Long) obj) // 将Object转换为Long
                    .sum();// 计算总使用大小
            long usedCount = pictureList.size();// 计算已使用图片数量
            // 4. 构建响应结果
            spaceUsageAnalyzeResponse.setUsedSize(usedSize);
            spaceUsageAnalyzeResponse.setMaxSize(null);// 这里没有具体的空间限制，所以设置为null
            spaceUsageAnalyzeResponse.setSizeUsageRatio(null);// 由于没有具体的空间限制，无法计算使用比例，所以设置为null
            spaceUsageAnalyzeResponse.setUsedCount(usedCount);// 已使用图片数量
            spaceUsageAnalyzeResponse.setMaxCount(null);// 这里没有具体的空间限制，所以设置
            spaceUsageAnalyzeResponse.setCountUsageRatio(null);// 由于没有具体的空间限制，无法计算使用比例，所以设置为null
            return spaceUsageAnalyzeResponse;
        } else {
            // 1. 校验权限
            checkSpaceAnalyzeAuth(spaceUsageAnalyzeRequest, loginUser);
            // 2. 查询
            Space space = spaceService.getById(spaceUsageAnalyzeRequest.getSpaceId());
            spaceUsageAnalyzeResponse.setUsedSize(space.getTotalSize());
            spaceUsageAnalyzeResponse.setMaxSize(space.getMaxSize());
            spaceUsageAnalyzeResponse.setUsedCount(space.getTotalCount());
            spaceUsageAnalyzeResponse.setMaxCount(space.getMaxCount());
            double sizeUsageRatio = NumberUtil.round(space.getTotalSize() * 100.0 / space.getMaxSize(), 2).doubleValue();
            spaceUsageAnalyzeResponse.setSizeUsageRatio(sizeUsageRatio);
            double countUsageRatio = NumberUtil.round(space.getTotalCount() * 100.0 / space.getMaxCount(), 2).doubleValue();
            spaceUsageAnalyzeResponse.setCountUsageRatio(countUsageRatio);
            return spaceUsageAnalyzeResponse;
        }
    }

    /**
     * 获取空间分类分析
     *
     * @param spaceCategoryAnalyzeRequest 空间分类分析请求
     * @param loginUser 登录用户
     * @return 空间分类分析结果
     */
    @Override
    public List<SpaceCategoryAnalyzeResponse> getAnalyzeSpaceCategory(SpaceCategoryAnalyzeRequest spaceCategoryAnalyzeRequest, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceCategoryAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);
        // 2. 校验权限
        // 这个业务只需要查picture表就可以了，所以直接调用checkSpaceAnalyzeAuth方法校验权限即可
        checkSpaceAnalyzeAuth(spaceCategoryAnalyzeRequest, loginUser);
        // 3. 查询数据
        // 因为需要picSize和category字段，所以可以使用sql语句查询
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        fillQueryWrapper(spaceCategoryAnalyzeRequest, queryWrapper);

        // 3.1 公共空间过滤未审核的图片
        if (spaceCategoryAnalyzeRequest.isQueryPublic()) {
            queryWrapper.eq("reviewStatus", 1);// 状态为1的图片是审核通过的图片
        }

        queryWrapper.select("category AS category", "COUNT(*) AS count", "SUM(picSize) AS totalSize")
                .groupBy("category");
        // 4. 构建响应结果
        return pictureService.getBaseMapper()
                .selectMaps(queryWrapper)
                .stream()
                .map(res -> {
                    String category = res.get("category") != null ? res.get("category").toString() : "未分类";
                    long count = ((Number) res.get("count")).longValue();
                    long totalSize = ((Number) res.get("totalSize")).longValue();
                    return new SpaceCategoryAnalyzeResponse(category, count, totalSize);
                }).toList();
    }

    /**
     * 获取空间标签分析
     *
     * @param spaceTagAnalyzeRequest 空间标签分析请求
     * @param loginUser 登录用户
     * @return 空间标签分析结果
     */
    @Override
    public List<SpaceTagAnalyzeResponse> getAnalyzeSpaceTag(SpaceTagAnalyzeRequest spaceTagAnalyzeRequest, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceTagAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);
        // 2. 校验权限
        checkSpaceAnalyzeAuth(spaceTagAnalyzeRequest, loginUser);// 这个业务只需要查picture表就可以了，所以直接调用checkSpaceAnalyzeAuth方法校验权限即可
        // 3. 构建查询条件
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        fillQueryWrapper(spaceTagAnalyzeRequest, queryWrapper);

        queryWrapper.select("tags");// 只查询标签字段，减少数据传输
        // 4. 查询数据
        // 这个tagsLists里面的每一个值是JSON字符串"[标签1,标签2,标签3]"，需要进一步拆分成单个标签，然后统计每个标签的数量和占比
        List<String> tagsJSONLists = pictureService.getBaseMapper()
                .selectObjs(queryWrapper)
                .stream()
                // :: 是一种方法引用，它可以将一个方法引用转换为一个Lambda表达式，这里的ObjectUtil::isNotNull就是一个方法引用，等价于 obj -> ObjectUtil.isNotNull(obj)，
                .filter(ObjectUtil::isNotNull)
                .map(Object::toString)
                .toList();

        // 5. Map 统计标签数量
        Map<String, Long> tagCountMap = tagsJSONLists.stream()
                // "["标签1","标签2","标签3"]", "["标签1","标签2","标签3"]" ==> "标签1","标签2","标签3","标签1","标签2","标签3"
                .flatMap(tagsJSON -> (JSONUtil.toList(tagsJSON, String.class)).stream())
                // 使用Collectors.groupingBy()方法进行分组，并使用Collectors.counting()方法进行计数
                .collect(Collectors.groupingBy(tag -> tag, Collectors.counting()));

        // 6. 构建响应结果
        // entrySet()方法将Map.Entry对象转换为Set对象，这样做的理由是entrySet()方法可以获取Map中的所有键值对
        // 比较value，然后进行排序，排序规则为：降序排列，
        // 最后将排序后的结果映射为SpaceTagAnalyzeResponse对象，并收集到List中返回
        return tagCountMap.entrySet()
                .stream()
                .sorted(
                        (entry1, entry2) -> Long.compare(
                                entry2.getValue(),
                                entry1.getValue()// 先2后1，降序排列
                        )
                )
                .map(entry -> new SpaceTagAnalyzeResponse(entry.getKey(), entry.getValue()))
                .toList();
    }

    /**
     * 获取空间大小分析
     *
     * @param spaceSizeAnalyzeRequest 空间大小分析请求
     * @param loginUser 登录用户
     * @return 空间大小分析结果
     */
    @Override
    public List<SpaceSizeAnalyzeResponse> getAnalyzeSpaceSize(SpaceSizeAnalyzeRequest spaceSizeAnalyzeRequest, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceSizeAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);
        // 2. 校验权限
        checkSpaceAnalyzeAuth(spaceSizeAnalyzeRequest, loginUser);
        // 3. 构建查询条件
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        fillQueryWrapper(spaceSizeAnalyzeRequest, queryWrapper);

        // 4. 获取数据
        queryWrapper.select("picSize");// 只查询图片大小字段，减少数据传输
        List<Long> picSizeList = pictureService.getBaseMapper()
                .selectObjs(queryWrapper)
                .stream()
                .map(size -> ((Number) size).longValue())
                .toList();
        // 5. 构建响应结果
        // 只需要遍历一次 picSizes 列表就可以按大小分别统计了
        return picSizeList.stream()
                .collect(Collectors.groupingBy(
                        size -> {
                            if (size < 100 * 1024) {
                                return "<100KB";
                            } else if (size < 500 * 1024) {
                                return "100KB-500KB";
                            } else if (size < 1024 * 1024) {
                                return "500KB-1MB";
                            } else {
                                return ">1MB";
                            }
                        }
                        , Collectors.counting()))
                .entrySet()
                .stream()
                .sorted(
                        // 先2后1，降序排列
                        (e1, e2) -> Long.compare(
                                e2.getValue(),
                                e1.getValue()))
                .map(sizeCountMap -> new SpaceSizeAnalyzeResponse(sizeCountMap.getKey(), sizeCountMap.getValue()))
                .toList();

    }

    /**
     * 获取用户上传行为分析请求
     *
     * @param spaceUserAnalyzeRequest 空间用户上传行为分析请求
     * @param loginUser 登录用户
     * @return 空间用户上传行为分析请求结果
     */
    @Override
    public List<SpaceUserAnalyzeResponse> getAnalyzeSpaceUser(SpaceUserAnalyzeRequest spaceUserAnalyzeRequest, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceUserAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);
        // 2. 校验权限
        checkSpaceAnalyzeAuth(spaceUserAnalyzeRequest, loginUser);
        // 3. 构建查询条件
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        fillQueryWrapper(spaceUserAnalyzeRequest, queryWrapper);

        // 4. 获取数据
        // 这个业务需要查询picture表的createTime和userId字段，
        // 然后根据时间区间和用户ID进行统计分析，统计每个用户在不同时间区间的上传数量，最后构建响应结果返回
        Long userId = spaceUserAnalyzeRequest.getUserId();
        queryWrapper.eq(ObjUtil.isNotNull(userId), "userId", userId);

        // 分析上传时间维度
        String timeDimension = spaceUserAnalyzeRequest.getTimeDimension();
        switch (timeDimension) {
            case "day":
                queryWrapper.select("DATE_FORMAT(createTime, '%Y-%m-%d') AS period", "COUNT(*) AS count");
                break;
            case "week":
                queryWrapper.select("YEARWEEK(createTime) AS period", "COUNT(*) AS count");
                break;
            case "month":
                queryWrapper.select("DATE_FORMAT(createTime, '%Y-%m') AS period", "COUNT(*) AS count");
                break;
            default:
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的时间维度");
        }

        // 5. 构建响应结果
        // 使用groupBy()方法进行分组排序
        queryWrapper.groupBy("period").orderByAsc("period");

        return pictureService.getBaseMapper()
                // selectMaps()方法将查询结果转换为Map对象（对象集合），然后进行流处理
                /*
                [
                  {"period": "2026-04-28", "count": 15},
                  {"period": "2026-04-29", "count": 23},
                  {"period": "2026-04-30", "count": 8}
                ]
                 */
                .selectMaps(queryWrapper)
                .stream()
                // map()方法将Map对象转换为SpaceUserAnalyzeResponse对象
                .map(res -> {
                    String period = res.get("period").toString();
                    long count = ((Number) res.get("count")).longValue();
                    return new SpaceUserAnalyzeResponse(period, count);
                }).toList();
    }

    /**
     * 通用方法1：检查空间分析权限
     *
     * @param spaceAnalyzeRequest 空间分析请求
     * @param loginUser 登录用户
     */
    private void checkSpaceAnalyzeAuth(SpaceAnalyzeRequest spaceAnalyzeRequest, User loginUser) {
        // 校验权限，分别是管理员和空间权限拥有者
        if (spaceAnalyzeRequest.isQueryAll() || spaceAnalyzeRequest.isQueryPublic()) {
            // 说明是管理员身份去查询公共图库分析或者全空间分析
            ThrowUtils.throwIf(!userService.isAdmin(loginUser), ErrorCode.NO_AUTH_ERROR, "只有管理员才能查询公共图库分析或者全空间分析");
        } else {
            // 说明查询的单个空间
            Long spaceId = spaceAnalyzeRequest.getSpaceId();
            ThrowUtils.throwIf(spaceId == null, ErrorCode.PARAMS_ERROR);
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
            spaceService.checkSpaceAuth(loginUser, space);
        }
    }

    /**
     * 通用方法2：构建查询参数根据分析范围填充查询对象
     * @param spaceAnalyzeRequest 空间分析请求
     * @param queryWrapper 查询对象
     */
    private void fillQueryWrapper(SpaceAnalyzeRequest spaceAnalyzeRequest, QueryWrapper<Picture> queryWrapper) {
        if (spaceAnalyzeRequest.isQueryAll()) {
            return;
        } else if (spaceAnalyzeRequest.isQueryPublic()) {
            queryWrapper.isNull("spaceId");
            return;
        } else {
            Long spaceId = spaceAnalyzeRequest.getSpaceId();
            if (spaceId != null) {
                queryWrapper.eq("spaceId", spaceId);
                return;
            }
        }
        throw new BusinessException(ErrorCode.PARAMS_ERROR, "无效的查询范围");
    }

    /**
     * 获取空间排行分析请求
     *
     * @param spaceRankAnalyzeRequest 空间排行分析请求
     * @param loginUser 登录用户
     * @return 空间排行分析请求结果
     */
    @Override
    public List<Space> getSpaceRankAnalyze(SpaceRankAnalyzeRequest spaceRankAnalyzeRequest, User loginUser) {
        ThrowUtils.throwIf(spaceRankAnalyzeRequest == null, ErrorCode.PARAMS_ERROR);

        // 仅管理员可查看空间排行
        ThrowUtils.throwIf(!userService.isAdmin(loginUser), ErrorCode.NO_AUTH_ERROR, "无权查看空间排行");

        // 构造查询条件
        QueryWrapper<Space> queryWrapper = new QueryWrapper<>();

        queryWrapper.select("id", "spaceName","userId", "totalSize")
                .orderByDesc("totalSize")
                .last("LIMIT " + spaceRankAnalyzeRequest.getTopN());

        return spaceService.list(queryWrapper);
    }
}


