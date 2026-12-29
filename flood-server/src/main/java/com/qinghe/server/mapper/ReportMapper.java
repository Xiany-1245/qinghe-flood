package com.qinghe.server.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import java.time.LocalDateTime;
import java.util.Map;

@Mapper
public interface ReportMapper {
    Map<String, Object> statistics(LocalDateTime start, LocalDateTime end);

    @Insert("""
            INSERT INTO daily_report(run_id,report_date,window_start,window_end,metrics)
            VALUES(#{runId},DATE(#{start}),#{start},#{end},#{metrics})
            """)
    void save(long runId, LocalDateTime start, LocalDateTime end, String metrics);
}
