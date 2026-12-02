package com.yzh.aizhikuresourcebackend.upload;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.manager.upload.MySqlUploadQuotaStore;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaStore;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadReserveCommand;
import com.yzh.aizhikuresourcebackend.mapper.ResourceAdmissionRequestMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceUsageDailyMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "UPLOAD_ADMISSION_TEST_JDBC", matches = ".+")
class UploadQuotaDatabaseCheck {
    @Test
    void conditionalUpdatesFenceExpiredExecutionsAndKeepTheCorrectDailyLedger() throws Exception {
        var dataSource = new DriverManagerDataSource(System.getenv("UPLOAD_ADMISSION_TEST_JDBC"),
                System.getenv("UPLOAD_ADMISSION_TEST_USER"), System.getenv("UPLOAD_ADMISSION_TEST_PASSWORD"));
        var jdbc = new JdbcTemplate(dataSource);
        var configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(false);
        configuration.addMapper(ResourceAdmissionRequestMapper.class);
        configuration.addMapper(ResourceUsageDailyMapper.class);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        var session = new SqlSessionTemplate(factory.getObject());
        var store = new MySqlUploadQuotaStore();
        ReflectionTestUtils.setField(store, "requestMapper", session.getMapper(ResourceAdmissionRequestMapper.class));
        ReflectionTestUtils.setField(store, "usageMapper", session.getMapper(ResourceUsageDailyMapper.class));
        ReflectionTestUtils.setField(store, "properties", new ResourceAdmissionProperties());
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        var firstDay = LocalDate.of(2026, 11, 20);
        var secondDay = firstDay.plusDays(1);
        long userId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;

        String finishedRequest = UUID.randomUUID().toString();
        var finished = tx.execute(s -> store.reserve(command(userId, finishedRequest, firstDay)).getRecord());
        assertTrue(store.markObjectKey(finished.getId(), finished.getAttempt(), "isolated/finished/"));
        ageReservation(jdbc, finished.getId());
        assertTrue(store.findStaleReserved(600, 100).stream().anyMatch(r -> r.getId().equals(finished.getId())));
        var race = java.util.concurrent.Executors.newSingleThreadExecutor();
        java.util.concurrent.Future<Boolean> cleanup;
        try {
            var cleanupStarted = new java.util.concurrent.CountDownLatch(1);
            cleanup = tx.execute(status -> {
                assertTrue(store.confirm(finished.getId(), finished.getAttempt(), 7, 100L));
                var task = race.submit(() -> tx.execute(inner -> {
                    cleanupStarted.countDown();
                    return store.expire(finished.getId(), finished.getAttempt(), 600);
                }));
                try {
                    assertTrue(cleanupStarted.await(5, java.util.concurrent.TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
                return task;
            });
            assertFalse(cleanup.get(5, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            race.shutdownNow();
        }

        String retryRequest = UUID.randomUUID().toString();
        var old = tx.execute(s -> store.reserve(command(userId, retryRequest, firstDay)).getRecord());
        assertTrue(store.markObjectKey(old.getId(), old.getAttempt(), "isolated/old/"));
        ageReservation(jdbc, old.getId());
        assertTrue(Boolean.TRUE.equals(tx.execute(s -> store.expire(old.getId(), old.getAttempt(), 600))));
        assertEquals(UploadQuotaStore.STATUS_CLEANUP_PENDING, store.findRequest(userId, retryRequest).orElseThrow().getStatus());
        assertFalse(Boolean.TRUE.equals(tx.execute(s -> store.confirm(old.getId(), old.getAttempt(), 7, 101L))));
        assertFalse(Boolean.TRUE.equals(tx.execute(s -> store.reacquire(old.getId(), command(userId, retryRequest, secondDay)).isCreated())));

        store.finishCleanup(old.getId(), old.getAttempt());
        var retry = tx.execute(s -> store.reacquire(old.getId(), command(userId, retryRequest, secondDay)).getRecord());
        assertEquals(old.getAttempt() + 1, retry.getAttempt());
        assertEquals(secondDay, retry.getUsageDate());
        assertFalse(store.markObjectKey(old.getId(), old.getAttempt(), "isolated/old/"));
        assertFalse(Boolean.TRUE.equals(tx.execute(s -> store.release(old.getId(), old.getAttempt(), "late failure"))));
        assertTrue(Boolean.TRUE.equals(tx.execute(s -> store.release(retry.getId(), retry.getAttempt(), "retry failed"))));
        assertEquals(1, store.usedCount(firstDay, UploadQuotaStore.DIM_USER_COUNT, String.valueOf(userId), "document"));
        assertEquals(0, store.usedCount(secondDay, UploadQuotaStore.DIM_USER_COUNT, String.valueOf(userId), "document"));
        assertEquals(7, store.usedBytes(firstDay, UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
        assertEquals(0, store.usedBytes(secondDay, UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
    }

    private void ageReservation(JdbcTemplate jdbc, long id) {
        jdbc.update("UPDATE resource_admission_request SET updateTime = NOW() - INTERVAL 601 SECOND WHERE id = ?", id);
    }

    private UploadReserveCommand command(long userId, String requestId, LocalDate date) {
        return UploadReserveCommand.builder()
                .userId(userId).requestId(requestId).resourceType("document").operation(UploadOperationEnum.FILE)
                .fingerprint("test-file").usageDate(date).reservedBytes(10)
                .userCountUsage(true).userCountLimit(10)
                .siteBytesUsage(true).siteBytesLimit(1_000)
                .build();
    }
}
