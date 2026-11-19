package com.yzh.aizhikuresourcebackend.like;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.LikeCountAppliedBatchMapper;
import com.yzh.aizhikuresourcebackend.mapper.LikeRelationStateMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.service.impl.LikeCountServiceImpl;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplier;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplyResult;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Stage 3 数据库幂等/对账断言（独立 main，不启动完整应用）。
 *
 * <p>只允许连接 {@code jdbc:mysql://127.0.0.1:<port>/like_stage3_*} 测试库；
 * 会 DROP 该库内的测试表，禁止指向业务库。运行前无需在业务库执行 DDL，
 * 本检查会自行加载 {@code sql/2026-11-17_like_v2_stage3.sql}。
 *
 * <p>Redis 由 Mockito 替身提供空 delta：本检查只验证 MySQL 侧
 * “批次幂等 → 检查点只加一次”和“对账以关系表覆盖检查点”。
 *
 * @author yzh
 * @since 2026/11/17
 */
public final class LikeCountDatabaseCheck {

    private static final String PICTURE = "picture";
    private static final String LIKE = "like";

    private static int checks;

    private LikeCountDatabaseCheck() {
    }

    /**
     * 入口：准备隔离库 → 启动最小 Spring 上下文 → 跑幂等与对账断言。
     *
     * @param args [0]=create_sql.sql，[1]=2026-11-17_like_v1.sql，
     *             [2]=2026-11-17_like_v2_stage3.sql
     * @throws Exception 断言失败或基础设施异常
     */
    public static void main(String[] args) throws Exception {
        String url = System.getenv("LIKE_COUNT_TEST_JDBC_URL");
        if (url == null
                || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/like_stage3_[a-z0-9_]+(?:\\?.*)?")) {
            throw new IllegalArgumentException("必须显式指定 loopback like_stage3_* 测试库 JDBC URL");
        }
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url,
                System.getenv().getOrDefault("LIKE_TEST_USER", "root"),
                System.getenv().getOrDefault("LIKE_TEST_PASSWORD", ""));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        resetSchema(jdbc, args[0], args[1], args[2]);

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(DataSource.class, () -> dataSource);
            context.registerBean(PlatformTransactionManager.class,
                    () -> new DataSourceTransactionManager(dataSource));
            context.registerBean(JdbcTemplate.class, () -> jdbc);
            context.registerBean(LikeProperties.class, () -> {
                LikeProperties properties = new LikeProperties();
                properties.getCount().setEnabled(true);
                properties.getCount().setDrainEnabled(true);
                properties.getCount().setReconcileEnabled(true);
                return properties;
            });
            context.register(TestConfig.class, LikeStore.class, LikeCountBatchApplier.class);
            context.refresh();

            LikeCountBatchApplier applier = context.getBean(LikeCountBatchApplier.class);
            LikeStore likeStore = context.getBean(LikeStore.class);
            LikeCountServiceImpl countService = countService(context, likeStore);

            runAssertions(applier, likeStore, countService, jdbc);
        }

        System.out.println("TOTAL_ASSERTIONS=" + checks);
    }

    /**
     * 幂等批次、ensureCount 初始化、对账修复三组断言。
     *
     * @param applier      幂等批次应用器
     * @param likeStore    持久化门面
     * @param countService 计数服务（Redis 为替身）
     * @param jdbc         直接 SQL 断言
     */
    private static void runAssertions(LikeCountBatchApplier applier, LikeStore likeStore,
                                      LikeCountServiceImpl countService, JdbcTemplate jdbc) {
        seedLikes(jdbc);

        // ── 1. 批次幂等：同一 batchId 应用两次只加一次 ──────────────────
        LikeCountBatchApplyResult first = applier.applyBatch("batch-A",
                Map.of(field(1L), 2L));
        check(first == LikeCountBatchApplyResult.APPLIED, "1 首次批次 APPLIED");
        check(countRow(jdbc, 1L) == 12L, "1 检查点 10 + 2 = 12");

        LikeCountBatchApplyResult replay = applier.applyBatch("batch-A",
                Map.of(field(1L), 2L));
        check(replay == LikeCountBatchApplyResult.DUPLICATE, "1 重放同批次 DUPLICATE");
        check(countRow(jdbc, 1L) == 12L, "1 重放后检查点仍为 12（只加一次）");

        LikeCountBatchApplyResult negative = applier.applyBatch("batch-B",
                Map.of(field(1L), -1L));
        check(negative == LikeCountBatchApplyResult.APPLIED && countRow(jdbc, 1L) == 11L,
                "1 负增量批次正常累减到 11");

        // ── 2. ensureCount：检查点缺失时按关系初始化，重复调用不叠加 ────
        jdbc.update("INSERT INTO resource_interaction(targetType,targetId,interactionType,userId) "
                + "VALUES(?,?,?,?)", PICTURE, 2L, LIKE, 20L);
        likeStore.ensureCount(PICTURE, 2L);
        check(countRow(jdbc, 2L) == 1L, "2 ensureCount 初始化检查点为 1");
        likeStore.ensureCount(PICTURE, 2L);
        check(countRow(jdbc, 2L) == 1L, "2 ensureCount 重复调用不叠加");

        // ── 3. 对账：检查点被改错时以关系表事实值覆盖 ──────────────────
        jdbc.update("UPDATE resource_like_count SET likeCount=99 WHERE targetType=? AND targetId=?",
                PICTURE, 1L);
        LikeCountReconcileVO fixed = countService.reconcile();
        check("FIXED".equals(fixed.getStatus()), "3 检查点被改错后对账报告 FIXED");
        check(fixed.getUpdated() >= 1, "3 至少修复 1 条检查点");
        check(countRow(jdbc, 1L) == 3L, "3 对账后检查点恢复为关系数 3");

        // ── 4. 停流后再次对账：无差异 ──────────────────────────────────
        LikeCountReconcileVO clean = countService.reconcile();
        check("CLEAN".equals(clean.getStatus()), "4 停流后对账报告 CLEAN");
        check(clean.getDiffAbsSum() == 0L, "4 停流后 diffAbsSum=0");

        // ── 5. 检查点行缺失但关系存在：对账补建行 ──────────────────────
        jdbc.update("INSERT INTO resource_interaction(targetType,targetId,interactionType,userId) "
                + "VALUES(?,?,?,?)", PICTURE, 3L, LIKE, 30L);
        LikeCountReconcileVO rebuilt = countService.reconcile();
        check("FIXED".equals(rebuilt.getStatus()), "5 缺行资源被对账发现");
        check(countRow(jdbc, 3L) == 1L, "5 对账补建检查点行并写入 1");

        // ── 6. 幂等批次与最终一致性对账结果一致 ────────────────────────
        Long relationTotal = jdbc.queryForObject("SELECT COUNT(*) FROM resource_interaction "
                + "WHERE interactionType=?", Long.class, LIKE);
        Long countTotal = jdbc.queryForObject(
                "SELECT COALESCE(SUM(likeCount),0) FROM resource_like_count WHERE targetType=?",
                Long.class, PICTURE);
        check(relationTotal != null && relationTotal.equals(countTotal),
                "6 关系总数与检查点总和一致");
    }

    /**
     * 构造计数服务：Redis 用 Mockito 替身返回空 delta，其余走真实 Bean。
     *
     * @param context   Spring 上下文
     * @param likeStore 持久化门面
     * @return 计数服务
     */
    private static LikeCountServiceImpl countService(AnnotationConfigApplicationContext context,
                                                     LikeStore likeStore) {
        LikeCountServiceImpl service = new LikeCountServiceImpl();
        ReflectionTestUtils.setField(service, "countStore",
                org.mockito.Mockito.mock(LikeCountStore.class));
        ReflectionTestUtils.setField(service, "likeStore", likeStore);
        ReflectionTestUtils.setField(service, "properties", context.getBean(LikeProperties.class));
        ReflectionTestUtils.setField(service, "batchApplier",
                context.getBean(LikeCountBatchApplier.class));
        ReflectionTestUtils.setField(service, "countMapper",
                context.getBean(ResourceLikeCountMapper.class));
        ReflectionTestUtils.setField(service, "interactionMapper",
                context.getBean(ResourceInteractionMapper.class));
        ReflectionTestUtils.setField(service, "metrics",
                org.mockito.Mockito.mock(LikeMetrics.class));
        ReflectionTestUtils.setField(service, "meterRegistry", new SimpleMeterRegistry());
        return service;
    }

    /**
     * 造数：picture:1 三条点赞关系 + 检查点 10（故意与关系不一致，供对账修复）。
     *
     * @param jdbc SQL 执行器
     */
    private static void seedLikes(JdbcTemplate jdbc) {
        for (long userId : new long[]{10L, 11L, 12L}) {
            jdbc.update("INSERT INTO resource_interaction(targetType,targetId,interactionType,userId) "
                    + "VALUES(?,?,?,?)", PICTURE, 1L, LIKE, userId);
        }
        jdbc.update("INSERT INTO resource_like_count(targetType,targetId,likeCount) VALUES(?,?,?)",
                PICTURE, 1L, 10L);
    }

    /**
     * 重建测试表并执行真实迁移 SQL。
     *
     * <p>⚠️ 只允许在 {@code like_stage3_*} 库执行；URL 守卫在 main 入口。
     *
     * @param jdbc            SQL 执行器
     * @param createSqlPath   项目主 DDL 路径
     * @param migrationPath   Stage 1 迁移 SQL
     * @param stage3SqlPath   Stage 3 迁移 SQL
     * @throws Exception 读取文件失败
     */
    private static void resetSchema(JdbcTemplate jdbc, String createSqlPath,
                                    String migrationPath, String stage3SqlPath) throws Exception {
        jdbc.execute("DROP TABLE IF EXISTS like_count_applied_batch");
        jdbc.execute("DROP TABLE IF EXISTS like_relation_state");
        jdbc.execute("DROP TABLE IF EXISTS like_command_receipt");
        jdbc.execute("DROP TABLE IF EXISTS resource_like_count");
        jdbc.execute("DROP TABLE IF EXISTS resource_interaction");
        jdbc.execute("DROP TABLE IF EXISTS picture");
        LikeDatabaseCheck.createAccessFixtures(jdbc);
        for (long id : new long[]{1L, 2L, 3L}) {
            jdbc.update("INSERT INTO picture(id,isDelete) VALUES(?,0)", id);
        }

        String baseSql = Files.readString(Path.of(createSqlPath));
        int begin = baseSql.indexOf("CREATE TABLE `resource_interaction`");
        int end = begin < 0 ? -1 : baseSql.indexOf(';', begin);
        if (begin < 0 || end < 0) {
            throw new IllegalStateException("create_sql.sql 中找不到 resource_interaction DDL");
        }
        jdbc.execute(baseSql.substring(begin, end));

        executeSqlFile(jdbc, migrationPath);
        executeSqlFile(jdbc, stage3SqlPath);
        LikeDatabaseCheck.addCountPendingColumn(jdbc);
    }

    /**
     * 按分号切分并执行 SQL 文件；忽略注释行。
     *
     * @param jdbc SQL 执行器
     * @param path SQL 文件路径
     * @throws Exception 读取失败
     */
    private static void executeSqlFile(JdbcTemplate jdbc, String path) throws Exception {
        String sql = Files.readString(Path.of(path));
        for (String raw : sql.split(";")) {
            String statement = raw.replaceAll("(?m)^\\s*--.*$", "").trim();
            if (!statement.isEmpty()) {
                jdbc.execute(statement);
            }
        }
    }

    private static String field(long targetId) {
        return PICTURE + ":" + targetId;
    }

    private static long countRow(JdbcTemplate jdbc, long targetId) {
        java.util.List<Long> rows = jdbc.queryForList("SELECT likeCount FROM resource_like_count "
                + "WHERE targetType=? AND targetId=?", Long.class, PICTURE, targetId);
        return rows.isEmpty() || rows.get(0) == null ? 0L : rows.get(0);
    }

    private static void check(boolean ok, String label) {
        if (!ok) {
            throw new AssertionError(label);
        }
        checks++;
        System.out.println("PASS " + label);
    }

    /**
     * 最小 Spring 上下文：只注册本检查需要的 Mapper 和事务 Bean。
     */
    @Configuration
    @EnableTransactionManagement
    static class TestConfig {

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(false);
            factory.setConfiguration(configuration);
            return factory.getObject();
        }

        @Bean
        MapperFactoryBean<LikeRelationStateMapper> likeRelationStateMapper(SqlSessionFactory factory) {
            return mapper(LikeRelationStateMapper.class, factory);
        }

        @Bean
        MapperFactoryBean<LikeCommandReceiptMapper> likeCommandReceiptMapper(SqlSessionFactory factory) {
            return mapper(LikeCommandReceiptMapper.class, factory);
        }

        @Bean
        MapperFactoryBean<ResourceLikeCountMapper> resourceLikeCountMapper(SqlSessionFactory factory) {
            return mapper(ResourceLikeCountMapper.class, factory);
        }

        @Bean
        MapperFactoryBean<ResourceInteractionMapper> resourceInteractionMapper(SqlSessionFactory factory) {
            return mapper(ResourceInteractionMapper.class, factory);
        }

        @Bean
        MapperFactoryBean<ResourceSpaceApplyMapper> resourceSpaceApplyMapper(SqlSessionFactory factory) {
            return mapper(ResourceSpaceApplyMapper.class, factory);
        }

        @Bean
        MapperFactoryBean<LikeCountAppliedBatchMapper> likeCountAppliedBatchMapper(
                SqlSessionFactory factory) {
            return mapper(LikeCountAppliedBatchMapper.class, factory);
        }

        private static <T> MapperFactoryBean<T> mapper(Class<T> type, SqlSessionFactory factory) {
            MapperFactoryBean<T> bean = new MapperFactoryBean<>(type);
            bean.setSqlSessionFactory(factory);
            return bean;
        }
    }
}
