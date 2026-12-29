package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.SchemeRequest;
import com.qinghe.pojo.vo.SchemeVO;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface SchemeMapper {
    List<SchemeVO> list(String code, String status, boolean selectable, long offset, int size);
    int count(String code, String status, boolean selectable);
    SchemeVO detail(long id);

    @Select("SELECT id FROM scheme ORDER BY id FOR UPDATE")
    List<Long> lockVersions();

    @Select("SELECT COALESCE(MAX(revision),0) FROM scheme WHERE code=#{code}")
    int latest(String code);

    @Select("SELECT id FROM scheme WHERE code=#{code} AND active_code IS NOT NULL")
    Long active(String code);

    @Select("SELECT id FROM scheme WHERE default_slot=1")
    Long defaultId();

    @Select("SELECT regression FROM scheme WHERE id=#{id}")
    String evidence(long id);

    @Insert("""
            INSERT INTO scheme(code,revision,name,model_id,param_id,source_ref,status,created_at)
            VALUES(#{s.code},#{revision},#{s.name},#{s.modelId},#{s.paramId},#{s.sourceRef},'DRAFT',NOW(3))
            """)
    void insert(SchemeRequest s, int revision);

    @Select("SELECT LAST_INSERT_ID()")
    long insertedId();

    @Update("UPDATE scheme SET status=#{status},active_code=NULL,default_slot=NULL WHERE id=#{id}")
    void changeStatus(long id, String status);

    @Update("""
            UPDATE scheme SET status='ACTIVE', active_code=code, regression=#{proof},
                              default_slot=IF(#{asDefault},1,NULL) WHERE id=#{id}
            """)
    void activate(long id, String proof, boolean asDefault);

    @Update("UPDATE scheme SET default_slot=NULL WHERE default_slot=1")
    void clearDefault();

    @Update("UPDATE scheme SET default_slot=1 WHERE id=#{id}")
    void makeDefault(long id);

    @Update("UPDATE job_def SET scheme_id=#{target} WHERE scheme_id=#{previous}")
    void switchJobs(long previous, long target);

    @Delete("""
            DELETE FROM scheme WHERE id=#{id} AND status='DRAFT'
              AND NOT EXISTS (SELECT 1 FROM job_def WHERE scheme_id=#{id})
              AND NOT EXISTS (SELECT 1 FROM forecast_task WHERE scheme_id=#{id})
            """)
    int deleteDraft(long id);
}
