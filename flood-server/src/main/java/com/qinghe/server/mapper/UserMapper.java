package com.qinghe.server.mapper;

import com.qinghe.pojo.vo.UserVO;
import com.qinghe.pojo.dto.UserRequest;
import org.apache.ibatis.annotations.Update;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;

import java.util.List;

@Mapper
public interface UserMapper {
    // 账号修改后使用新的登录版本，旧令牌无法恢复使用。
    String COLUMNS = """
            SELECT u.id,u.username,u.display_name,u.role_code,u.enabled,
                   COALESCE((SELECT MAX(a.id) FROM audit_log a
                             WHERE a.object_type='USER' AND a.object_key=CAST(u.id AS CHAR)
                               AND a.action_code='USER_UPDATE'),0) auth_version
            FROM sys_user u
            """;

    @Select(COLUMNS + " WHERE u.id=#{id} FOR UPDATE")
    UserVO lock(long id);

    @Select("SELECT id FROM sys_user WHERE enabled=1 AND role_code='ADMIN' FOR UPDATE")
    List<Long> admins();

    @Update("""
            UPDATE sys_user SET display_name=#{input.displayName},role_code=#{input.role},
                   enabled=#{input.enabled},password_hash=COALESCE(#{hash},password_hash)
            WHERE id=#{id}
            """)
    void update(long id, UserRequest.Update input, String hash);

    @Select(COLUMNS + "WHERE username = #{username}")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    UserVO find(String username);

    @Select("SELECT password_hash FROM sys_user WHERE id = #{id}")
    String passwordHash(long id);

    @Insert("""
            INSERT INTO sys_user(username, display_name, password_hash, role_code, enabled, created_at)
            VALUES(#{username}, #{name}, #{hash}, #{role}, 1, CURRENT_TIMESTAMP(3))
            """)
    void insert(String username, String name, String hash, String role);

    String FILTER = """
            <where>
              <if test="role != null">AND role_code = #{role}</if>
              <if test="enabled != null">AND enabled = #{enabled}</if>
            </where>
            """;

    @Select("<script>" + COLUMNS + FILTER + " ORDER BY id LIMIT #{size} OFFSET #{offset}</script>")
    List<UserVO> list(String role, Boolean enabled, int size, long offset);

    @Select("<script>SELECT COUNT(*) FROM sys_user " + FILTER + "</script>")
    int count(String role, Boolean enabled);
}
