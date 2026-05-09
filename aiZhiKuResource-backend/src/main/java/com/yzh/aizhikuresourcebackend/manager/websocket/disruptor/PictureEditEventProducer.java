package com.yzh.aizhikuresourcebackend.manager.websocket.disruptor;

import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.manager.websocket.model.PictureEditRequestMessage;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

/**
 * 图片编辑事件生产者 ---> 生产者，负责发布图片编辑事件
 * 它的作用就是将图片编辑事件发布到 disruptor 中，供消费者处理
 * 为了保证在停机时所有的消息都能够被处理，我们通过 `shutdown` 方法完成 Disruptor 的优雅停机。
 *
 * @author yzh
 * @since 2026/5/9
 */
@Component
@Slf4j
public class PictureEditEventProducer {

    @Resource
    Disruptor<PictureEditEvent> pictureEditEventDisruptor;

    public void publishEvent(PictureEditRequestMessage pictureEditRequestMessage, WebSocketSession session, User user, Long pictureId) {
        // 发布图片编辑事件
        // 获取事件Event所在缓冲区
        RingBuffer<PictureEditEvent> ringBuffer = pictureEditEventDisruptor.getRingBuffer();
        long next = ringBuffer.next();// 获取下一个可用位置的序号

        // 将事件填充到缓冲区中 ---> 向 `RingBuffer` 写入数据
        PictureEditEvent pictureEditEvent = ringBuffer.get(next);
        pictureEditEvent.setPictureEditRequestMessage(pictureEditRequestMessage);
        pictureEditEvent.setSession(session);
        pictureEditEvent.setUser(user);
        pictureEditEvent.setPictureId(pictureId);

        // 发布事件 ---> 让消费者能够消费到这个事件
        ringBuffer.publish(next);
        log.info("图片编辑事件生产者发布了一个图片编辑事件: {}", pictureEditRequestMessage);
    }

    /**
     * 优雅的关闭 Disruptor
     */
    @PreDestroy // 在 Spring 容器销毁 Bean 之前调用
    public void shutdown() {
        pictureEditEventDisruptor.shutdown();
    }

}
