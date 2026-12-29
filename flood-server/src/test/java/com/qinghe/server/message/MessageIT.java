package com.qinghe.server.message;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.MessageVO;
import com.qinghe.server.mapper.MessageMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.service.MessageService;
import com.qinghe.server.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class MessageIT {
    @Autowired MockMvc mvc;
    @Autowired JwtUtils jwt;
    @Autowired UserMapper users;
    @Autowired MessageMapper mapper;
    @Autowired MessageService messages;
    @Autowired ObjectMapper json;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transactions;
    @LocalServerPort int port;

    @Test
    @Transactional
    void inboxAndRead() throws Exception {
        var leader = users.find("leader");
        String auth = "Bearer " + jwt.generate(leader);
        String key = UUID.randomUUID().toString();
        long task = System.nanoTime();
        messages.task(task, "REVIEW", "预报待审核", "请审核", "LEADER");
        var message = mapper.recipients("REVIEW:" + task).get(0);
        assertEquals(leader.userId(), message.userId());
        mvc.perform(get("/api/v1/messages").header("Authorization", auth).param("unread", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].messageId").value(message.messageId()))
                .andExpect(jsonPath("$.items[0].userId").doesNotExist());
        String url = "/api/v1/messages/" + message.messageId() + "/read";
        mvc.perform(put(url).header("Authorization", "Bearer " + jwt.generate(users.find("admin")))
                .header("Idempotency-Key", key)).andExpect(status().isNotFound());
        var read = put(url).header("Authorization", auth).header("Idempotency-Key", key);
        var result = mvc.perform(read).andExpect(status().isOk()).andExpect(jsonPath("$.readAt").exists())
                .andReturn().getResponse();
        mvc.perform(read).andExpect(content().bytes(result.getContentAsByteArray()));
        mvc.perform(put("/api/v1/messages/1/read").header("Authorization", auth).header("Idempotency-Key", key))
                .andExpect(status().is(message.messageId() == 1 ? 200 : 409));
        mvc.perform(get("/api/v1/messages").header("Authorization", auth).param("unread", "false"))
                .andExpect(jsonPath("$.items[0].messageId").value(message.messageId()));
    }

    private WebSocket connect(String token, BlockingQueue<String> frames) {
        var uri = URI.create("ws://127.0.0.1:" + port + "/ws/v1/messages");
        var socket = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(uri, new WebSocket.Listener() {
            @Override
            public CompletionStage<?> onText(WebSocket socket, CharSequence text, boolean last) {
                frames.add(text.toString());
                socket.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
                frames.add("closed:" + code);
                return null;
            }
        }).orTimeout(5, TimeUnit.SECONDS).join();
        socket.sendText("{\"type\":\"AUTH\",\"accessToken\":\"" + token + "\"}", true).join();
        return socket;
    }

    @Test
    void pushAfterCommit() throws Exception {
        var leader = users.find("leader");
        var frames = new LinkedBlockingQueue<String>();
        connect("invalid", frames);
        assertEquals("closed:1008", frames.poll(5, TimeUnit.SECONDS));
        var socket = connect(jwt.generate(leader), frames);
        try {
            assertEquals("AUTH_OK", json.readTree(frames.poll(5, TimeUnit.SECONDS)).get("type").asText());
            var message = new MessageVO(701, leader.userId(), "REVIEW", "待审核", "请审核",
                    101L, null, OffsetDateTime.now(), null);
            transactions.executeWithoutResult(tx -> {
                messages.task(System.nanoTime(), "REVIEW", "回滚", "不推送", "LEADER");
                tx.setRollbackOnly();
            });
            transactions.executeWithoutResult(tx -> {
                events.publishEvent(new MessageVO(702, users.find("admin").userId(), "FAILED", "失败",
                        "其他用户", 102L, null, OffsetDateTime.now(), null));
                events.publishEvent(message);
                assertTrue(frames.isEmpty());
            });
            var frame = json.readTree(frames.poll(5, TimeUnit.SECONDS));
            assertEquals("MESSAGE", frame.get("type").asText());
            assertEquals(701, frame.at("/data/messageId").asLong());
            assertFalse(frame.get("data").has("userId"));
            assertNull(frames.poll(250, TimeUnit.MILLISECONDS));
        } finally {
            socket.abort();
        }
    }
}
