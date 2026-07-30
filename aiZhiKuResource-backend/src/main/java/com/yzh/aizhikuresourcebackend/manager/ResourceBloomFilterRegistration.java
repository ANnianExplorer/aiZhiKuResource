package com.yzh.aizhikuresourcebackend.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.VideoService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * 布隆过滤器定时登记遗漏的兜底扫描
 *
 * @author yzh
 * @since 2026/7/30
 **/
@Component
@Slf4j
public class ResourceBloomFilterRegistration {

    @Resource
    private ResourceExistenceBloomFilter resourceExistenceBloomFilter;

    @Resource
    private PictureService pictureService;

    @Resource
    private DocumentService documentService;

    @Resource
    private VideoService videoService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;


    /**
     * 布隆过滤器登记补偿任务
     * <p>
     * 用途：兜底 §5.1 register() 调用因进程崩溃/Redis 抖动而丢失的极小概率场景。
     * RBloomFilter.add() 对同一元素重复调用是幂等的，不需要先判断是否已登记，直接重新 add 即可。
     * <p>
     * 关键设计：用主键 ID 游标代替时间范围查询，避免在没有索引的 createTime 字段上做全表扫描：
     * - Redis 里维护一个"上次扫描到的最大 ID"水位线（watermark）
     * - 每次只查 "id > watermark" 且限制条数的一小段，命中主键索引，查询代价与表总行数无关
     * - 回退一小段 ID（BACKTRACK_ID_SPAN）重新扫描，是为了覆盖"ID 更大的事务反而先提交"
     *   这种极端并发场景（自增 ID 分配顺序和事务提交顺序理论上可能不完全一致），
     *   由于 add() 幂等，重复扫描到的 ID 重新 register 一次没有任何副作用
     */
    @Scheduled(fixedRate = 86400000) // 每 24 小时执行一次
    @DistributedScheduledLock(key = "bloom:compensateRegister", leaseSeconds = 300)
    public void compensateBloomFilterRegistration() {
        compensateOneType(ResourceTypeEnum.PICTURE.getValue(), pictureService, Picture::getId, ResourceTypeEnum.PICTURE.getValue());
        compensateOneType(ResourceTypeEnum.DOCUMENT.getValue(), documentService, Document::getId, ResourceTypeEnum.DOCUMENT.getValue());
        compensateOneType(ResourceTypeEnum.VIDEO.getValue(), videoService, Video::getId, ResourceTypeEnum.VIDEO.getValue());
    }

    private <T> void compensateOneType(String watermarkKey, IService<T> service,
                                       SFunction<T, Long> idGetter, String bloomType) {
        String redisKey = "aiZhiKu:bloom:watermark:" + watermarkKey;
        long watermark = Optional.ofNullable(stringRedisTemplate.opsForValue().get(redisKey))
                .map(Long::parseLong).orElse(0L);
        long backtrackFrom = Math.max(0, watermark - BACKTRACK_ID_SPAN); // 回退一小段，覆盖乱序提交

        List<T> rows = service.list(new LambdaQueryWrapper<T>()
                .select(idGetter)
                .gt(idGetter, backtrackFrom)
                .orderByAsc(idGetter)
                .last("LIMIT 2000")); // 限制单次扫描条数，避免突发大批量插入时一次查询过大

        if (rows.isEmpty()) return;

        long maxIdSeen = watermark;
        for (T row : rows) {
            Long id = idGetter.apply(row);
            resourceExistenceBloomFilter.register(bloomType, id);
            maxIdSeen = Math.max(maxIdSeen, id);
        }
        stringRedisTemplate.opsForValue().set(redisKey, String.valueOf(maxIdSeen));
        log.info("布隆过滤器登记补偿[{}]: 扫描 {} 条，水位线 {} → {}", bloomType, rows.size(), watermark, maxIdSeen);
    }

    /** 每次回退重新扫描的 ID 跨度，覆盖极端并发下自增 ID 分配顺序与事务提交顺序不一致的场景 */
    private static final long BACKTRACK_ID_SPAN = 200L;


    @PostConstruct
    public void warmUp() {
        // 异步执行，不阻塞应用启动
        CompletableFuture.runAsync(() -> warmUpOneType(ResourceTypeEnum.PICTURE.getValue(), pictureService, Picture::getId));
        CompletableFuture.runAsync(() -> warmUpOneType(ResourceTypeEnum.DOCUMENT.getValue(), documentService, Document::getId));
        CompletableFuture.runAsync(() -> warmUpOneType(ResourceTypeEnum.VIDEO.getValue(), videoService, Video::getId));
    }

    /**
     * 分批按 ID 游标推进扫描存量数据，而不是一次性 list() 全表：
     * - 避免一次性把百万级行的结果集加载进 JVM 内存（大表下可能直接 OOM 或触发长时间 GC）
     * - 避免一条大查询长时间占用数据库连接和 IO 资源（分批之间可以让出连接池给正常业务请求）
     * - 复用 §5.1.1 用的同一个 Redis 水位线 key，预热结束后水位线正好停在"当前最大 id"，
     *   之后 compensateBloomFilterRegistration() 定时任务直接从这个位置继续往后扫，无需额外处理衔接
     */
    private <T> void warmUpOneType(String bloomType, IService<T> service, SFunction<T, Long> idGetter) {
        String redisKey = "aiZhiKu:bloom:watermark:" + bloomType;
        long cursor = 0L;
        long total = 0L;
        while (true) {
            List<T> batch = service.list(new LambdaQueryWrapper<T>()
                    .select(idGetter)
                    .gt(idGetter, cursor)
                    .orderByAsc(idGetter)
                    .last("LIMIT 2000")); // 每批 2000 条，命中主键索引范围扫描，单批耗时可控
            if (batch.isEmpty()) break;

            for (T row : batch) {
                Long id = idGetter.apply(row);
                resourceExistenceBloomFilter.register(bloomType, id);
                cursor = Math.max(cursor, id);
            }
            total += batch.size();
        }
        stringRedisTemplate.opsForValue().set(redisKey, String.valueOf(cursor)); // 水位线对齐，供补偿任务续扫
        log.info("布隆过滤器预热完成：{} {} 条，水位线={}", bloomType, total, cursor);
    }
}
