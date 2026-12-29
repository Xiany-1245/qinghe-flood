package com.qinghe.server.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.MessageVO;
import com.qinghe.server.interceptor.TokenInterceptor;
import com.qinghe.server.interceptor.TokenInterceptor.Login;
import io.jsonwebtoken.JwtException;
import jakarta.websocket.*;
import jakarta.websocket.server.ServerContainer;
import jakarta.websocket.server.ServerEndpointConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.context.ServletWebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class MessageSocket extends Endpoint {
    private final TokenInterceptor tokens;
    private final ObjectMapper json;
    private final Map<Session, Login> online = new ConcurrentHashMap<>();

    // 在内嵌 Tomcat 注册站内消息通道。
    @EventListener
    public void register(ServletWebServerInitializedEvent event) throws DeploymentException {
        var context = event.getApplicationContext().getServletContext();
        var container = (ServerContainer) context.getAttribute(ServerContainer.class.getName());
        var config = ServerEndpointConfig.Builder.create(MessageSocket.class, "/ws/v1/messages")
                .configurator(new ServerEndpointConfig.Configurator() {
                    @Override
                    public <T> T getEndpointInstance(Class<T> type) {
                        return type.cast(MessageSocket.this);
                    }
                }).build();
        container.addEndpoint(config);
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {
        session.setMaxIdleTimeout(10000);
        session.addMessageHandler(String.class, text -> authenticate(session, text));
    }

    // 首帧校验登录令牌，连接只绑定当前账号。
    private void authenticate(Session session, String text) {
        try {
            var frame = json.readTree(text);
            if (online.containsKey(session) || !"AUTH".equals(frame.path("type").asText())) {
                close(session);
                return;
            }
            var login = tokens.authenticate(frame.path("accessToken").asText());
            session.setMaxIdleTimeout(0);
            online.put(session, login);
            session.getAsyncRemote().sendText("{\"type\":\"AUTH_OK\"}");
        } catch (JwtException | IllegalArgumentException | JsonProcessingException ex) {
            close(session);
        }
    }

    // 事务提交后推送给收件人的所有在线设备。
    @TransactionalEventListener
    public void push(MessageVO message) throws JsonProcessingException {
        if (online.isEmpty()) return;
        String frame = json.writeValueAsString(Map.of("type", "MESSAGE", "data", message));
        online.forEach((session, login) -> {
            if (login.user().userId() != message.userId()) return;
            if (!tokens.active(login)) {
                close(session);
            } else if (session.isOpen()) {
                session.getAsyncRemote().sendText(frame, result -> {
                    if (!result.isOK()) close(session);
                });
            }
        });
    }

    @Scheduled(fixedDelay = 15000)
    public void checkLogins() {
        online.forEach((session, login) -> {
            if (!tokens.active(login)) close(session);
        });
    }

    @Override
    public void onClose(Session session, CloseReason reason) {
        online.remove(session);
    }

    private void close(Session session) {
        online.remove(session);
        try {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Session ended"));
        } catch (IOException ex) {
            log.debug("消息连接已断开", ex);
        }
    }
}
