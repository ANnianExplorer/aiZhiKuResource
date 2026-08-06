package com.yzh.aizhikuresourcebackend.ai.sensitive;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class SensitiveWordFilterTest {

    private SensitiveWordFilter buildFilter(String... words) {
        SensitiveWordFilter filter = new SensitiveWordFilter();
        filter.build(Arrays.asList(words));
        return filter;
    }

    @Test
    void 精确命中() {
        SensitiveWordFilter f = buildFilter("色情", "赌博");
        assertEquals(List.of("色情"), f.scan("这是一个色情网站"));
        assertEquals("这是一个**网站", f.replace("这是一个色情网站"));
    }

    @Test
    void 谐音归一化命中() {
        SensitiveWordFilter f = buildFilter("色情");
        assertEquals(1, f.scan("色青").size(), "色青 谐音应命中 色情");
    }

    @Test
    void 干扰字符跳过命中() {
        SensitiveWordFilter f = buildFilter("赌博");
        assertEquals(1, f.scan("赌 博").size(), "空格干扰应命中");
        assertEquals(1, f.scan("赌X博").size(), "字符插入应命中");
    }

    @Test
    void 未命中返回空() {
        SensitiveWordFilter f = buildFilter("赌博");
        assertTrue(f.scan("学习编程").isEmpty());
    }
}