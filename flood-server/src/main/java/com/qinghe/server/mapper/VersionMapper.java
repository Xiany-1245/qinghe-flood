package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.VersionRequest;
import com.qinghe.pojo.vo.ModelVersion;
import com.qinghe.pojo.vo.ParameterVersion;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface VersionMapper {
    String MODELS = "SELECT id, version_code, artifact_ref, registered_at FROM model_version ";

    @Select(MODELS + "ORDER BY id DESC LIMIT #{size} OFFSET #{offset}")
    List<ModelVersion> models(long offset, int size);

    @Select("SELECT COUNT(*) FROM model_version")
    int modelCount();

    @Select(MODELS + "WHERE id=#{id}")
    ModelVersion model(long id);

    @Select(MODELS + "WHERE version_code=#{code}")
    ModelVersion modelByCode(String code);

    @Insert("INSERT INTO model_version(version_code,artifact_ref,registered_at) VALUES(#{versionCode},#{artifactRef},NOW(3))")
    void addModel(VersionRequest.Model model);

    @Select("SELECT COUNT(*) FROM param_version")
    int parameterCount();

    List<ParameterVersion> parameters(long offset, int size);
    ParameterVersion parameter(long id);
    ParameterVersion parameterByCode(String code);

    @Insert("""
            INSERT INTO param_version(version_code, reason, created_at,
                k, wum, wlm, wdm, c, b, im, sm, ex, ki, kg, cs, ci, cg, ke, x)
            VALUES(#{versionCode}, #{reason}, NOW(3),
                #{values.K}, #{values.WUM}, #{values.WLM}, #{values.WDM}, #{values.C}, #{values.B},
                #{values.IM}, #{values.SM}, #{values.EX}, #{values.KI}, #{values.KG}, #{values.CS},
                #{values.CI}, #{values.CG}, #{values.KE}, #{values.X})
            """)
    void addParameters(VersionRequest.Parameters input);

    @Select("SELECT step_hours FROM basin WHERE code='QINGHE'")
    int stepHours();

    @Select("SELECT id FROM sys_user WHERE id=#{actor} FOR UPDATE")
    long lockActor(long actor);

    @Select("""
            SELECT detail FROM audit_log WHERE actor_id=#{actor} AND action_code=#{action}
              AND detail ->> '$.key'=BINARY #{key}
            """)
    String receipt(long actor, String action, String key);

    @Insert("""
            INSERT INTO audit_log(actor_id, object_type, object_key, action_code, reason, detail, occurred_at)
            VALUES(#{actor}, #{type}, #{objectKey}, #{action}, #{reason}, #{detail}, NOW(3))
            """)
    void audit(long actor, String type, String objectKey, String action, String reason, String detail);
}
