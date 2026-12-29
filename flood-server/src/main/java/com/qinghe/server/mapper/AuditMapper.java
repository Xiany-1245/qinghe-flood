package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.AuditQuery;
import com.qinghe.pojo.vo.AuditEntry;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface AuditMapper {
    List<AuditEntry> list(@Param("q") AuditQuery query, @Param("offset") long offset);
    int count(@Param("q") AuditQuery query);
}
