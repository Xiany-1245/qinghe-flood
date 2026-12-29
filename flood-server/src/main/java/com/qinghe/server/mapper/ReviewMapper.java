package com.qinghe.server.mapper;

import org.apache.ibatis.annotations.*;
import java.time.OffsetDateTime;

@Mapper
public interface ReviewMapper {
    record Receipt(long taskId, String reason, String response) {}

    @Select("""
            SELECT a.task_id,a.reason,COALESCE(a.detail->'$.response',p.content)
            FROM audit_log a LEFT JOIN product p ON p.task_id=a.task_id
            WHERE a.actor_id=#{actor} AND a.action_code=#{action} AND a.detail->>'$.key'=BINARY #{key}
            """)
    Receipt receipt(long actor, String action, String key);

    @Update("""
            UPDATE forecast_task SET status=#{target}
            WHERE id=#{id} AND kind='BUSINESS' AND status=#{expected}
            """)
    int transition(long id, String expected, String target);

    @Select("SELECT provenance FROM forecast_snapshot WHERE task_id=#{id}")
    String provenance(long id);

    @Insert("""
            INSERT INTO product(task_id,product_no,signed_by,signed_at,content)
            VALUES(#{id},#{number},#{signer},#{time},#{content})
            """)
    void publish(long id, String number, long signer, OffsetDateTime time, String content);

    @Insert("""
            INSERT INTO inbox(user_id,event_key,body,created_at)
            SELECT id,CONCAT(#{type},':',#{id}),
                   JSON_OBJECT('type',#{type},'title',#{title},'body',#{body},'taskId',#{id}),NOW(3)
            FROM sys_user WHERE enabled=1 AND role_code=#{role}
            """)
    void notifyRole(long id, String role, String type, String title, String body);
}
