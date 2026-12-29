package com.qinghe.server.service;

import com.qinghe.pojo.vo.MessageVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.mapper.MessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MessageService {
    private final MessageMapper messages;
    private final BatchMapper batches;
    private final ApplicationEventPublisher events;

    public PageResult<MessageVO> list(long userId, Boolean unread, int page, int size) {
        var items = messages.list(userId, unread, (page - 1L) * size, size);
        return new PageResult<>(items, page, size, messages.count(userId, unread));
    }

    public record ReadResult(MessageVO message, boolean conflict) {}

    // 仅更新本人消息，保留第一次阅读时间。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReadResult read(long userId, long id, String key) {
        batches.lockActor(userId);
        Long previous = messages.previous(userId, key);
        if (previous != null && previous != id) return new ReadResult(null, true);
        if (previous == null) {
            messages.markRead(userId, id);
        }
        var message = messages.find(userId, id);
        if (message != null && previous == null) messages.receipt(userId, id, key);
        return new ReadResult(message, false);
    }

    @Transactional
    public void task(long id, String type, String title, String body, String... roles) {
        send(type + ":" + id, type, title, body, "taskId", id, roles);
    }

    @Transactional
    public void remind(long runId, long taskId) {
        send("REMINDER:" + runId + ":" + taskId, "REMINDER", "待审核预报提醒",
                "预报任务 " + taskId + " 仍在等待审核。", "taskId", taskId, "LEADER");
    }

    @Transactional
    public void quality(long issueId, long batchId, String field) {
        send("QUALITY:" + issueId, "QUALITY", "观测数据异常",
                "批次 " + batchId + " 的 " + field + " 存在异常，请复核。", "batchId", batchId,
                "FORECASTER", "LEADER");
    }

    // 入箱后按收件人发布消息事件。
    private void send(String key, String type, String title, String body, String field, long id, String... roles) {
        messages.send(key, type, title, body, field, id, roles);
        messages.recipients(key).forEach(events::publishEvent);
    }
}
