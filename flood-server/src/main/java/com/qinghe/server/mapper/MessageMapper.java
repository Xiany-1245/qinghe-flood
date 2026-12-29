package com.qinghe.server.mapper;

import com.qinghe.pojo.vo.MessageVO;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface MessageMapper {
    String SELECT = """
            SELECT id,user_id,body->>'$.type' message_type,body->>'$.title' title,body->>'$.body' content,
                   body->>'$.taskId' task_id,body->>'$.batchId' batch_id,created_at,read_at FROM inbox
            """;

    String FILTER = """
            WHERE user_id=#{userId}
            <if test="unread != null">AND (read_at IS NULL)=#{unread}</if>
            """;

    @Select("<script>" + SELECT + FILTER + " ORDER BY created_at DESC,id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<MessageVO> list(long userId, Boolean unread, long offset, int size);

    @Select("<script>SELECT COUNT(*) FROM inbox " + FILTER + "</script>")
    int count(long userId, Boolean unread);

    @Select(SELECT + " WHERE user_id=#{userId} AND id=#{id}")
    MessageVO find(long userId, long id);

    @Update("UPDATE inbox SET read_at=NOW(3) WHERE user_id=#{userId} AND id=#{id} AND read_at IS NULL")
    int markRead(long userId, long id);

    @Select("""
            SELECT object_key FROM audit_log WHERE actor_id=#{userId} AND action_code='MESSAGE_READ'
              AND detail->>'$.key'=BINARY #{key}
            """)
    Long previous(long userId, String key);

    @Insert("""
            INSERT INTO audit_log(actor_id,object_type,object_key,action_code,detail,occurred_at)
            VALUES(#{userId},'MESSAGE',#{id},'MESSAGE_READ',JSON_OBJECT('key',#{key}),NOW(3))
            """)
    void receipt(long userId, long id, String key);

    @Insert("""
            <script>
            INSERT INTO inbox(user_id,event_key,body,created_at)
            SELECT id,#{eventKey},JSON_OBJECT('type',#{type},'title',#{title},'body',#{body},
                   #{sourceField},#{sourceId}),NOW(3)
            FROM sys_user WHERE enabled=1 AND role_code IN
            <foreach collection="roles" item="role" open="(" separator="," close=")">#{role}</foreach>
            </script>
            """)
    void send(String eventKey, String type, String title, String body, String sourceField, long sourceId, String[] roles);

    @Select(SELECT + " WHERE event_key=#{eventKey}")
    List<MessageVO> recipients(String eventKey);
}
