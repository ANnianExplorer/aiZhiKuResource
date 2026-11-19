package com.yzh.aizhikuresourcebackend.like;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeTargetChecker;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.LikeRelationStateMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Stage 1 数据库正确性断言（独立 main，不启动完整应用）。
 *
 * <p>只允许连接 {@code jdbc:mysql://127.0.0.1:<port>/like_stage1_*} 测试库；
 * 会 DROP 该库内的测试表，禁止指向业务库。运行方式见
 * {@code docs/likes/plans/2026-11-17-stage-0-1-基线-and-MySQL正确性.md} Task 1.8。
 *
 * @author yzh
 * @since 2026/11/17
 */
public final class LikeDatabaseCheck {

    private static final String LIKE = "like";
    private static final String PICTURE = "picture";

    private static int checks;

    private LikeDatabaseCheck() {
    }

    /**
     * 入口：准备隔离库 → 启动最小 Spring 上下文 → 跑 13 组基础断言与资源权限断言。
     *
     * @param args [0]=create_sql.sql 路径，[1]=2026-11-17_like_v1.sql 路径
     * @throws Exception 断言失败或基础设施异常
     */
    public static void main(String[] args) throws Exception {
        String url = System.getenv("LIKE_TEST_JDBC_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/like_stage1_[a-z0-9_]+(?:\\?.*)?")) {
            throw new IllegalArgumentException("必须显式指定 loopback like_stage1_* 测试库 JDBC URL");
        }
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url,
                System.getenv().getOrDefault("LIKE_TEST_USER", "root"),
                System.getenv().getOrDefault("LIKE_TEST_PASSWORD", ""));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        resetSchema(jdbc, args[0], args[1]);

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(DataSource.class, () -> dataSource);
            context.registerBean(PlatformTransactionManager.class,
                    () -> new DataSourceTransactionManager(dataSource));
            context.registerBean(JdbcTemplate.class, () -> jdbc);
            context.register(TestConfig.class, LikeStore.class, LikeTargetChecker.class,
                    LikeApplyService.class);
            context.refresh();

            LikeApplyService service = context.getBean(LikeApplyService.class);
            LikeStore store = context.getBean(LikeStore.class);
            runAssertions(service, store, jdbc);
            checkResourcePermissions(context.getBean(LikeTargetChecker.class), service, jdbc);
        }

        System.out.println("TOTAL_ASSERTIONS=" + checks);
    }

    /**
     * 13 组断言；顺序固定，后面的场景依赖前面的状态。
     *
     * @param service 事务裁决服务
     * @param store   持久化门面
     * @param jdbc    直接 SQL 断言
     * @throws Exception 并发任务异常
     */
    private static void runAssertions(LikeApplyService service, LikeStore store, JdbcTemplate jdbc)
            throws Exception {
        // ── 1. 首次点赞 ────────────────────────────────────────────────
        LikeCommand first = command(10, 20001, true, 0);
        LikeCommandResultVO r1 = service.apply(first, "127.0.0.1", "JUnit");
        check(r1.status() == LikeCommandStatusEnum.APPLIED && r1.changed()
                        && "1".equals(r1.resultVersion()) && Boolean.TRUE.equals(r1.resultLiked()),
                "1 首次点赞 APPLIED/v1/changed");
        check(relationCount(jdbc, 10, 20001) == 1 && countRow(jdbc, 20001) == 1,
                "1 关系存在且计数=1");

        // ── 2. 同 requestId 同载荷重放 ──────────────────────────────────
        LikeCommandResultVO replay = service.apply(first, "127.0.0.1", "JUnit");
        // 重放必须返回同终态，但 changed 必须是 false：调用方据此跳过提交后 delta，
        // 否则 MQ 至少一次投递会把计数加两次。回执表仍保留首次的 changed=true 供审计。
        check(replay.status() == LikeCommandStatusEnum.APPLIED && !replay.changed()
                        && r1.resultVersion().equals(replay.resultVersion())
                        && r1.resultLiked().equals(replay.resultLiked()),
                "2 重放返回同终态且 changed=false");
        check(stateVersion(jdbc, 10, 20001) == 1 && countRow(jdbc, 20001) == 1,
                "2 重放不推进版本/计数");

        // ── 3. 同 requestId 不同载荷 ────────────────────────────────────
        LikeCommand reused = new LikeCommand(1, first.requestId(), "10", PICTURE, "20001",
                false, "0");
        check(service.apply(reused, "127.0.0.1", "JUnit").status()
                == LikeCommandStatusEnum.KEY_REUSED, "3 requestId 复用于不同载荷被拒");
        check(store.findReceipt(10, first.requestId()).result().equals(r1),
                "3 原回执未被覆盖");

        // ── 4. 同状态点赞 ──────────────────────────────────────────────
        LikeCommandResultVO noop = service.apply(command(10, 20001, true, 1),
                "127.0.0.1", "JUnit");
        check(noop.status() == LikeCommandStatusEnum.APPLIED && !noop.changed()
                        && "2".equals(noop.resultVersion()),
                "4 同态 APPLIED/changed=false/版本推进");
        check(countRow(jdbc, 20001) == 1, "4 同态不改计数");

        // ── 5. 旧 expectedVersion ──────────────────────────────────────
        LikeCommandResultVO stale = service.apply(command(10, 20001, true, 0),
                "127.0.0.1", "JUnit");
        check(stale.status() == LikeCommandStatusEnum.CONFLICT
                        && "2".equals(stale.resultVersion()),
                "5 旧版本 CONFLICT 且返回当前版本");

        // ── 6. 取消点赞 ────────────────────────────────────────────────
        LikeCommandResultVO undo = service.apply(command(10, 20001, false, 2),
                "127.0.0.1", "JUnit");
        check(undo.status() == LikeCommandStatusEnum.APPLIED && undo.changed()
                        && "3".equals(undo.resultVersion()),
                "6 取消 APPLIED/v3/changed");
        check(relationCount(jdbc, 10, 20001) == 0 && countRow(jdbc, 20001) == 0
                        && stateLiked(jdbc, 10, 20001) == 0,
                "6 关系删除、计数=0、状态=未点赞");

        // ── 7. 取消后迟到的旧点赞 ──────────────────────────────────────
        LikeCommandResultVO late = service.apply(command(10, 20001, true, 0),
                "127.0.0.1", "JUnit");
        check(late.status() == LikeCommandStatusEnum.CONFLICT && relationCount(jdbc, 10, 20001) == 0,
                "7 迟到点赞不能复活关系");

        // ── 8. 历史关系存在但无状态行 ──────────────────────────────────
        jdbc.update("INSERT INTO resource_interaction(targetType,targetId,interactionType,userId) "
                + "VALUES(?,?,?,?)", PICTURE, 20001, LIKE, 30);
        check(store.relation(30, PICTURE, 20001).liked()
                        && store.relation(30, PICTURE, 20001).version() == 0,
                "8 无状态行时从历史关系推导 liked/version=0");
        LikeCommandResultVO migrated = service.apply(command(30, 20001, false, 0),
                "127.0.0.1", "JUnit");
        check(migrated.status() == LikeCommandStatusEnum.APPLIED && migrated.changed()
                        && "1".equals(migrated.resultVersion()),
                "8 历史关系初始化后取消成功");
        check(relationCount(jdbc, 30, 20001) == 0 && stateVersion(jdbc, 30, 20001) == 1,
                "8 历史关系删除且状态行版本=1");

        // ── 9. 收藏关系不被点赞操作影响 ────────────────────────────────
        jdbc.update("INSERT INTO resource_interaction(targetType,targetId,interactionType,userId) "
                + "VALUES(?,?,?,?)", PICTURE, 20001, "favorite", 10);
        LikeCommandResultVO relike = service.apply(command(10, 20001, true, 3),
                "127.0.0.1", "JUnit");
        check(relike.status() == LikeCommandStatusEnum.APPLIED && countRow(jdbc, 20001) == 1,
                "9 重新点赞计数=1");
        check(favoriteCount(jdbc, 10, 20001) == 1, "9 收藏关系未被删除/修改");

        // ── 10. 资源已删除 ─────────────────────────────────────────────
        jdbc.update("UPDATE picture SET isDelete=1 WHERE id=?", 20001);
        long before = countRow(jdbc, 20001);
        LikeCommandResultVO rejected = service.apply(command(40, 20001, true, 0),
                "127.0.0.1", "JUnit");
        check(rejected.status() == LikeCommandStatusEnum.REJECTED && !rejected.changed()
                        && countRow(jdbc, 20001) == before && relationCount(jdbc, 40, 20001) == 0,
                "10 已删除资源 REJECTED 且关系/计数不变");
        jdbc.update("UPDATE picture SET isDelete=0 WHERE id=?", 20001);

        // ── 11. 40 并发同 requestId ────────────────────────────────────
        LikeCommand duplicate = command(50, 20002, true, 0);
        List<Callable<LikeCommandResultVO>> duplicateTasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            duplicateTasks.add(() -> service.apply(duplicate, "127.0.0.1", "JUnit"));
        }
        for (LikeCommandResultVO result : runConcurrently(duplicateTasks)) {
            check(result.status() == LikeCommandStatusEnum.APPLIED, "11 并发同 requestId 全部 APPLIED");
        }
        check(stateVersion(jdbc, 50, 20002) == 1 && countRow(jdbc, 20002) == 1,
                "11 40 个并发只推进一个版本、计数=1");

        // ── 12. 40 并发不同 requestId、同一 v0 ─────────────────────────
        List<Callable<LikeCommandResultVO>> conflictTasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            conflictTasks.add(() -> service.apply(command(60, 20003, true, 0),
                    "127.0.0.1", "JUnit"));
        }
        int applied = 0;
        int conflict = 0;
        for (LikeCommandResultVO result : runConcurrently(conflictTasks)) {
            if (result.status() == LikeCommandStatusEnum.APPLIED) {
                applied++;
            } else if (result.status() == LikeCommandStatusEnum.CONFLICT) {
                conflict++;
            }
        }
        check(applied == 1 && conflict == 39, "12 并发不同命令 1 APPLIED + 39 CONFLICT");
        check(stateVersion(jdbc, 60, 20003) == 1 && countRow(jdbc, 20003) == 1,
                "12 并发后版本=1、计数=1");

        // ── 13. 全量对账 ───────────────────────────────────────────────
        Long relationTotal = jdbc.queryForObject(
                "SELECT COUNT(*) FROM resource_interaction WHERE interactionType=?", Long.class, LIKE);
        Long countTotal = jdbc.queryForObject(
                "SELECT COALESCE(SUM(likeCount),0) FROM resource_like_count", Long.class);
        check(relationTotal != null && relationTotal.equals(countTotal),
                "13 关系总数与计数检查点一致");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM like_command_receipt WHERE outcome='PROCESSING'",
                Integer.class) == 0, "13 没有残留 PROCESSING 回执");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM like_relation_state s "
                        + "LEFT JOIN resource_interaction i ON i.targetType=s.targetType "
                        + "AND i.targetId=s.targetId AND i.userId=s.userId AND i.interactionType='like' "
                        + "WHERE s.liked=1 AND i.id IS NULL", Integer.class) == 0,
                "13 不存在 liked=1 但关系缺失");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM resource_interaction i "
                        + "LEFT JOIN like_relation_state s ON i.targetType=s.targetType "
                        + "AND i.targetId=s.targetId AND i.userId=s.userId "
                        + "WHERE i.interactionType='like' AND (s.userId IS NULL OR s.liked=0)",
                Integer.class) == 0, "13 不存在关系存在但状态未点赞");
    }

    /**
     * 重建测试表并执行真实迁移 SQL。
     *
     * <p>⚠️ 只允许在 {@code like_stage1_*} 库执行；URL 守卫在 main 入口。
     *
     * @param jdbc           SQL 执行器
     * @param createSqlPath  项目主 DDL 路径
     * @param migrationPath  点赞迁移 SQL 路径
     * @throws Exception 读取文件失败
     */
    private static void resetSchema(JdbcTemplate jdbc, String createSqlPath, String migrationPath)
            throws Exception {
        jdbc.execute("DROP TABLE IF EXISTS like_relation_state");
        jdbc.execute("DROP TABLE IF EXISTS like_command_receipt");
        jdbc.execute("DROP TABLE IF EXISTS resource_like_count");
        jdbc.execute("DROP TABLE IF EXISTS resource_interaction");
        jdbc.execute("DROP TABLE IF EXISTS picture");
        createAccessFixtures(jdbc);
        for (long id : new long[]{20001L, 20002L, 20003L}) {
            jdbc.update("INSERT INTO picture(id,isDelete) VALUES(?,0)", id);
        }

        String baseSql = Files.readString(Path.of(createSqlPath));
        int begin = baseSql.indexOf("CREATE TABLE `resource_interaction`");
        int end = begin < 0 ? -1 : baseSql.indexOf(';', begin);
        if (begin < 0 || end < 0) {
            throw new IllegalStateException("create_sql.sql 中找不到 resource_interaction DDL");
        }
        jdbc.execute(baseSql.substring(begin, end));

        String migrationSql = Files.readString(Path.of(migrationPath));
        for (String raw : migrationSql.split(";")) {
            String statement = raw.replaceAll("(?m)^\\s*--.*$", "").trim();
            if (!statement.isEmpty()) {
                jdbc.execute(statement);
            }
        }
        addCountPendingColumn(jdbc);
    }

    /**
     * Phase B1 列：测试库的 v1 SQL 是历史基准，这里补上 countPending。
     *
     * @param jdbc SQL 执行器
     */
    static void addCountPendingColumn(JdbcTemplate jdbc) {
        jdbc.execute("ALTER TABLE like_command_receipt "
                + "ADD COLUMN countPending TINYINT NOT NULL DEFAULT 0");
    }

    /** 为独立 MySQL 检查建最小权限夹具，库名限制由各自 main 入口负责。 */
    static void createAccessFixtures(JdbcTemplate jdbc) {
        jdbc.execute("CREATE TABLE picture(id BIGINT PRIMARY KEY, userId BIGINT NOT NULL DEFAULT 10, "
                + "spaceId BIGINT NULL, reviewStatus INT NOT NULL DEFAULT 1, visibility VARCHAR(16) NULL, "
                + "isDelete TINYINT NOT NULL DEFAULT 0) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS user(id BIGINT PRIMARY KEY, userRole VARCHAR(16) NOT NULL, "
                + "isDelete TINYINT NOT NULL DEFAULT 0) ENGINE=InnoDB");
        for (long userId : new long[]{10, 11, 12, 30, 40, 50, 60}) {
            jdbc.update("INSERT IGNORE INTO user(id,userRole) VALUES(?,'user')", userId);
        }
    }

    /** 覆盖公开、团队、跨空间共享和撤权后的写事务副作用。 */
    private static void checkResourcePermissions(LikeTargetChecker checker, LikeApplyService service,
                                                 JdbcTemplate jdbc) {
        jdbc.execute("CREATE TABLE IF NOT EXISTS space(id BIGINT PRIMARY KEY, userId BIGINT, "
                + "spaceType INT, isDelete TINYINT NOT NULL DEFAULT 0) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS space_user(spaceId BIGINT, userId BIGINT, "
                + "spaceRole VARCHAR(16), PRIMARY KEY(spaceId,userId)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS resource_space_apply(bizType VARCHAR(16), bizId BIGINT, "
                + "sourceSpaceId BIGINT, targetSpaceId BIGINT, status VARCHAR(16), "
                + "PRIMARY KEY(bizType,bizId,targetSpaceId)) ENGINE=InnoDB");
        jdbc.update("INSERT IGNORE INTO user(id,userRole) VALUES(70,'admin')");
        jdbc.update("INSERT IGNORE INTO space(id,userId,spaceType) VALUES(90001,10,0),(90002,10,1),(90003,10,1)");
        jdbc.update("INSERT IGNORE INTO space_user(spaceId,userId,spaceRole) VALUES(90002,30,'viewer'),(90003,40,'viewer')");
        jdbc.update("INSERT INTO picture(id,spaceId,reviewStatus,visibility) VALUES"
                + "(21001,NULL,1,'shared'),(21002,NULL,1,NULL),(21003,NULL,0,'shared'),"
                + "(21004,90001,1,'private'),(21005,90002,1,'team'),(21006,90002,1,'private'),"
                + "(21007,90001,1,'private')");
        check(checker.canInteract(30,"picture",21001,false), "公开资源允许访问");
        check(checker.canInteract(30,"picture",21002,false), "公共库兼容存量 NULL 可见性");
        check(!checker.canInteract(30,"picture",21003,false), "他人待审资源拒绝访问");
        check(!checker.canInteract(30,"picture",21004,false), "私有空间非所有者拒绝访问");
        check(checker.canInteract(10,"picture",21004,false), "私有空间所有者允许访问");
        check(checker.canInteract(30,"picture",21005,false), "团队浏览角色允许访问");
        check(!checker.canInteract(30,"picture",21006,false), "团队空间私有资源拒绝普通成员");
        check(checker.canInteract(10,"picture",21006,false), "团队空间私有资源允许所有者");
        check(checker.canInteract(70,"picture",21006,false), "管理员允许访问团队空间私有资源");
        check(checker.canInteract(10,"picture",21007,false), "私有资源所有者允许访问");
        check(!checker.canInteract(40,"picture",21007,false), "跨空间共享前私有资源拒绝目标成员");
        jdbc.update("INSERT INTO resource_space_apply VALUES('picture',21007,90001,90003,'approve') "
                + "ON DUPLICATE KEY UPDATE status='approve'");
        check(checker.canInteract(40,"picture",21007,false), "私有资源跨空间共享后允许目标成员");
        jdbc.update("UPDATE resource_space_apply SET status='reject' WHERE bizId=21007");
        check(!checker.canInteract(40,"picture",21007,false), "私有资源撤权后拒绝目标成员");
        check(!checker.canInteract(40,"picture",21005,false), "共享前目标空间成员无权限");
        jdbc.update("INSERT INTO resource_space_apply VALUES('picture',21005,90002,90003,'approve') "
                + "ON DUPLICATE KEY UPDATE status='approve'");
        check(checker.canInteract(40,"picture",21005,false), "共享审批通过后允许目标空间成员访问");
        LikeCommand queued = command(40, 21005, true, 0);
        jdbc.update("UPDATE resource_space_apply SET status='reject' WHERE bizId=21005");
        LikeCommandResultVO result = service.apply(queued, null, null);
        check(result.status() == LikeCommandStatusEnum.REJECTED
                && result.resultVersion() == null && result.resultLiked() == null, "消费前撤权拒绝且无状态泄露");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM like_relation_state WHERE targetId=21005",
                        Integer.class) == 0
                && jdbc.queryForObject("SELECT COUNT(*) FROM resource_like_count WHERE targetId=21005",
                        Integer.class) == 0
                && relationCount(jdbc, 40, 21005) == 0, "撤权裁决不建立状态、关系或计数");
        check(!checker.canInteract(99999,"picture",21001,false), "无效账号无法互动");
    }

    /**
     * 构造一条测试命令。
     *
     * @param userId   用户 ID
     * @param targetId 资源 ID
     * @param liked    目标状态
     * @param version  期望版本
     * @return 命令
     */
    private static LikeCommand command(long userId, long targetId, boolean liked, long version) {
        return new LikeCommand(1, UUID.randomUUID().toString(), Long.toString(userId),
                PICTURE, Long.toString(targetId), liked, Long.toString(version));
    }

    /**
     * 在固定 8 线程池执行并发任务并收集结果。
     *
     * @param tasks 任务列表
     * @return 与提交顺序一致的结果
     * @throws Exception 任务异常
     */
    private static List<LikeCommandResultVO> runConcurrently(
            List<Callable<LikeCommandResultVO>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<LikeCommandResultVO>> futures = pool.invokeAll(tasks);
            List<LikeCommandResultVO> results = new ArrayList<>(futures.size());
            for (Future<LikeCommandResultVO> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdown();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private static int relationCount(JdbcTemplate jdbc, long userId, long targetId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM resource_interaction "
                        + "WHERE targetType=? AND targetId=? AND userId=? AND interactionType=?",
                Integer.class, PICTURE, targetId, userId, LIKE);
        return value == null ? 0 : value;
    }

    private static int favoriteCount(JdbcTemplate jdbc, long userId, long targetId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM resource_interaction "
                        + "WHERE targetType=? AND targetId=? AND userId=? AND interactionType='favorite'",
                Integer.class, PICTURE, targetId, userId);
        return value == null ? 0 : value;
    }

    private static long countRow(JdbcTemplate jdbc, long targetId) {
        List<Long> rows = jdbc.queryForList("SELECT likeCount FROM resource_like_count "
                + "WHERE targetType=? AND targetId=?", Long.class, PICTURE, targetId);
        return rows.isEmpty() || rows.get(0) == null ? 0L : rows.get(0);
    }

    private static long stateVersion(JdbcTemplate jdbc, long userId, long targetId) {
        List<Long> rows = jdbc.queryForList("SELECT version FROM like_relation_state "
                + "WHERE targetType=? AND targetId=? AND userId=?", Long.class, PICTURE, targetId, userId);
        return rows.isEmpty() || rows.get(0) == null ? 0L : rows.get(0);
    }

    private static int stateLiked(JdbcTemplate jdbc, long userId, long targetId) {
        List<Integer> rows = jdbc.queryForList("SELECT liked FROM like_relation_state "
                + "WHERE targetType=? AND targetId=? AND userId=?", Integer.class, PICTURE, targetId, userId);
        return rows.isEmpty() || rows.get(0) == null ? 0 : rows.get(0);
    }

    private static void check(boolean ok, String label) {
        if (!ok) {
            throw new AssertionError(label);
        }
        checks++;
        System.out.println("PASS " + label);
    }

    /**
     * 最小 Spring 上下文：只注册本测试需要的 Mapper 和事务服务。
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

        private static <T> MapperFactoryBean<T> mapper(Class<T> type, SqlSessionFactory factory) {
            MapperFactoryBean<T> bean = new MapperFactoryBean<>(type);
            bean.setSqlSessionFactory(factory);
            return bean;
        }
    }
}
