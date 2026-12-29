package com.qinghe.server.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import com.qinghe.pojo.vo.DailyReportVO;
import java.time.LocalDate;
import java.util.List;
import java.time.LocalDateTime;
import java.util.Map;

@Mapper
public interface ReportMapper {
    List<DailyReportVO> list(LocalDate date, long offset, int size);
    int count(LocalDate date);
    DailyReportVO find(long runId);

    Map<String, Object> statistics(LocalDateTime start, LocalDateTime end);

    @Insert("""
            INSERT INTO daily_report(run_id,report_date,window_start,window_end,metrics)
            VALUES(#{runId},DATE(#{start}),#{start},#{end},#{metrics})
            """)
    void save(long runId, LocalDateTime start, LocalDateTime end, String metrics);
}
