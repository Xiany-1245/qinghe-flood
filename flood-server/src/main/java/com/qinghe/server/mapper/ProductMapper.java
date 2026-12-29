package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.ProductQuery;
import com.qinghe.pojo.vo.ForecastDetail;
import org.apache.ibatis.annotations.*;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper
public interface ProductMapper {
    List<ForecastDetail> list(@Param("q") ProductQuery query, @Param("offset") long offset);
    int count(@Param("q") ProductQuery query);

    @Select("SELECT content FROM product WHERE product_no=#{number}")
    String content(String number);

    record Trace(long taskId, Long sourceId, String sourceProductNo, Long runId, OffsetDateTime frozenAt,
                 String modelInput, String evaluation, String provenance, String metrics) {}

    @Select("""
            SELECT t.id,t.source_id,original.product_no,t.run_id,s.frozen_at,
                   s.model_input,s.evaluation,s.provenance,t.metrics
            FROM product p JOIN forecast_task t ON t.id=p.task_id
            JOIN forecast_snapshot s ON s.task_id=t.id
            LEFT JOIN product original ON original.task_id=t.source_id
            WHERE p.product_no=#{number}
            """)
    Trace trace(String number);

    record Revision(long taskId, String status, String productNo) {}

    @Select("""
            SELECT t.id,t.status,p.product_no FROM forecast_task t
            LEFT JOIN product p ON p.task_id=t.id
            WHERE t.source_id=#{id} AND t.kind='BUSINESS' ORDER BY t.id
            """)
    List<Revision> revisions(long id);
}
