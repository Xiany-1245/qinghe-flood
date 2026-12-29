package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.Thresholds;
import com.qinghe.pojo.vo.BasinVO;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface BasinMapper {
    record Basin(long id, String name, double areaKm2, int stepHours, double warnQ, double guaranteeQ) {}

    @Select("SELECT id,name,area_km2,step_hours,warn_q,guarantee_q FROM basin ORDER BY id")
    List<Basin> list();

    @Select("SELECT id,name,code,kind,weight FROM station WHERE basin_id=#{id} ORDER BY id")
    List<BasinVO.Station> stations(long id);

    @Select("SELECT warn_q,guarantee_q FROM basin WHERE id=#{id} FOR UPDATE")
    Thresholds lock(long id);

    @Update("UPDATE basin SET warn_q=#{values.warnQ},guarantee_q=#{values.guaranteeQ} WHERE id=#{id}")
    void update(long id, Thresholds values);

    String FILTER = """
            <where>
                <if test="basinId != null">AND basin_id=#{basinId}</if>
                <if test="purpose != null">AND purpose=#{purpose}</if>
            </where>
            """;

    @Select("""
            <script>
            SELECT id,basin_id,code,purpose,start_at,end_at,period_count,initial_state FROM flood_event
            """ + FILTER + " ORDER BY start_at,id LIMIT #{size} OFFSET #{offset}</script>")
    List<BasinVO.Event> events(Long basinId, String purpose, long offset, int size);

    @Select("<script>SELECT COUNT(*) FROM flood_event " + FILTER + "</script>")
    int count(Long basinId, String purpose);
}
