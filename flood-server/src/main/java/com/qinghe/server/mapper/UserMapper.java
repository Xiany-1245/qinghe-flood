package com.qinghe.server.mapper;

import com.qinghe.pojo.vo.UserVO;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;

import java.util.List;

@Mapper
public interface UserMapper {
    String COLUMNS = "SELECT id, username, display_name, role_code, enabled FROM sys_user ";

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
