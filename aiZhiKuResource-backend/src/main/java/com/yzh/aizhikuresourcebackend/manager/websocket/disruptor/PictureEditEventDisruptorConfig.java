package com.yzh.aizhikuresourcebackend.manager.websocket.disruptor;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import com.lmax.disruptor.dsl.Disruptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 图片编辑事件 disruptor 配置类
 * 负责创建 disruptor 实例，并将事件处理器注册到 disruptor 中
 *
 * @author yzh
 * @since 2026/5/9
 */
@Configuration
public class PictureEditEventDisruptorConfig {

    @Resource
    private PictureEditEventWorkHandler pictureEditEventWorkHandler;

    @Bean("pictureEditEventDisruptor")
    public Disruptor<PictureEditEvent> pictureEditEventDisruptor() {

        // 定义 ringBufferSize
        int ringBufferSize = 1024 * 256;

        Disruptor<PictureEditEvent> disruptor =
                new Disruptor<>(
                        PictureEditEvent::new,
                        ringBufferSize,
                        ThreadFactoryBuilder.create().setNamePrefix("pictureEditEventDisruptor").build()
                );
        // 注册事件处理器 消费者
        disruptor.handleEventsWithWorkerPool(pictureEditEventWorkHandler);

        // 启动 disruptor
        disruptor.start();

        return disruptor;
    }

}