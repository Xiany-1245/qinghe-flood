-- 青河流域洪水预报系统（二期） | MySQL 8.4 | 结构评审稿
-- 仅在选定的空库执行。无删表、建库、用户或数据写入语句。
SET NAMES utf8mb4;

CREATE TABLE `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` VARCHAR(64) NOT NULL COMMENT '登录名',
  `password_hash` VARCHAR(255) NOT NULL COMMENT '密码散列',
  `display_name` VARCHAR(64) NOT NULL COMMENT '显示名',
  `role_code` VARCHAR(16) NOT NULL COMMENT 'FORECASTER 预报员、LEADER 值班长、ADMIN 管理员',
  `enabled` TINYINT NOT NULL COMMENT '1 启用，0 停用',
  `created_at` DATETIME(3) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_sys_user_1 (`username`),
  CONSTRAINT ck_sys_user_1 CHECK (role_code IN ('FORECASTER','LEADER','ADMIN')),
  CONSTRAINT ck_sys_user_2 CHECK (enabled IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户';

CREATE TABLE `basin` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` VARCHAR(32) NOT NULL COMMENT '流域编码',
  `name` VARCHAR(80) NOT NULL COMMENT '流域名称',
  `area_km2` DOUBLE NOT NULL COMMENT '面积（km²）',
  `step_hours` INT NOT NULL COMMENT '时段长度（小时）',
  `warn_q` DOUBLE NOT NULL COMMENT '警戒流量（m³/s）',
  `guarantee_q` DOUBLE NOT NULL COMMENT '保证流量（m³/s）',
  `config` JSON NOT NULL COMMENT '出口、水库、换算系数、蒸散发分配与汇流方式',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_basin_1 (`code`),
  CONSTRAINT ck_basin_1 CHECK (area_km2>0 AND step_hours>0),
  CONSTRAINT ck_basin_2 CHECK (warn_q>=0 AND guarantee_q>warn_q)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='流域';

CREATE TABLE `station` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `basin_id` BIGINT NOT NULL COMMENT '所属流域',
  `code` VARCHAR(32) NOT NULL COMMENT '站点编码',
  `name` VARCHAR(64) NOT NULL COMMENT '站名',
  `kind` VARCHAR(12) NOT NULL COMMENT 'RAIN 雨量站、GAUGE 水文站',
  `weight` DECIMAL(9,8) NULL COMMENT '雨量站泰森权重',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_station_1 (`basin_id`, `code`),
  CONSTRAINT fk_station_basin_id FOREIGN KEY (`basin_id`) REFERENCES `basin` (`id`),
  CONSTRAINT ck_station_1 CHECK ((kind='RAIN' AND weight IS NOT NULL AND weight BETWEEN 0 AND 1) OR (kind='GAUGE' AND weight IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='水文站点';

CREATE TABLE `flood_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `basin_id` BIGINT NOT NULL COMMENT '所属流域',
  `code` VARCHAR(32) NOT NULL COMMENT '样本编号，如 event4',
  `purpose` VARCHAR(16) NOT NULL COMMENT 'CALIBRATION 率定或 VALIDATION 检验',
  `start_at` DATETIME(3) NOT NULL COMMENT '首时刻',
  `end_at` DATETIME(3) NOT NULL COMMENT '末时刻',
  `period_count` INT NOT NULL COMMENT '预期时段数',
  `initial_state` JSON NOT NULL COMMENT 'WU、WL、WD、S、QS、QI、QG',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_flood_event_1 (`basin_id`, `code`),
  CONSTRAINT fk_flood_event_basin_id FOREIGN KEY (`basin_id`) REFERENCES `basin` (`id`),
  CONSTRAINT ck_flood_event_1 CHECK (purpose IN ('CALIBRATION','VALIDATION')),
  CONSTRAINT ck_flood_event_2 CHECK (start_at<=end_at AND period_count>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='洪水场次';

CREATE TABLE `import_batch` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `event_id` BIGINT NOT NULL COMMENT '目标场次',
  `file_name` VARCHAR(255) NOT NULL COMMENT 'CSV 文件名',
  `file_digest` CHAR(64) NOT NULL COMMENT '原文件摘要',
  `status` VARCHAR(16) NOT NULL COMMENT 'REJECTED 拒收、BLOCKED 待修复、DEGRADED 降级、READY 可用',
  `imported_at` DATETIME(3) NOT NULL COMMENT '实际到报时间',
  `checked_at` DATETIME(3) NULL COMMENT '最近质控时间',
  PRIMARY KEY (`id`),
  KEY ix_import_batch_1 (`event_id`, `imported_at`),
  CONSTRAINT fk_import_batch_event_id FOREIGN KEY (`event_id`) REFERENCES `flood_event` (`id`),
  CONSTRAINT ck_import_batch_1 CHECK (status IN ('REJECTED','BLOCKED','DEGRADED','READY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='导入批次';

CREATE TABLE `observation` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_id` BIGINT NOT NULL COMMENT '导入批次',
  `line_no` INT NOT NULL COMMENT 'CSV 行号，含表头',
  `observed_at` DATETIME(3) NULL COMMENT '经校验或更正后的观测时间',
  `rain_mm` DOUBLE NULL COMMENT '当前面雨量（mm）',
  `em_mm` DOUBLE NULL COMMENT '当前蒸发皿读数（mm）',
  `observed_q` DOUBLE NULL COMMENT '当前实测流量（m³/s），只用于评分',
  `raw_row` JSON NOT NULL COMMENT '原行各列原文，区分空串与 -999',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_observation_1 (`batch_id`, `line_no`),
  KEY ix_observation_1 (`batch_id`, `observed_at`),
  CONSTRAINT fk_observation_batch_id FOREIGN KEY (`batch_id`) REFERENCES `import_batch` (`id`),
  CONSTRAINT ck_observation_1 CHECK (line_no>1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='时段观测';

CREATE TABLE `station_rain` (
  `obs_id` BIGINT NOT NULL COMMENT '观测行',
  `station_id` BIGINT NOT NULL COMMENT '雨量站',
  `rain_mm` DOUBLE NULL COMMENT '站点时段雨量（mm），缺测为空',
  PRIMARY KEY (`obs_id`, `station_id`),
  KEY ix_station_rain_1 (`station_id`, `obs_id`),
  CONSTRAINT fk_station_rain_obs_id FOREIGN KEY (`obs_id`) REFERENCES `observation` (`id`),
  CONSTRAINT fk_station_rain_station_id FOREIGN KEY (`station_id`) REFERENCES `station` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='单站雨量';

CREATE TABLE `quality_issue` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_id` BIGINT NOT NULL COMMENT '问题批次',
  `line_no` INT NULL COMMENT '原始行号，文件级可空',
  `observed_at` DATETIME(3) NULL COMMENT '可识别的异常时刻',
  `field_name` VARCHAR(64) NOT NULL COMMENT '字段或文件标识',
  `raw_value` TEXT NULL COMMENT '首次检测值',
  `kind` VARCHAR(32) NOT NULL COMMENT '缺测、负值、时间、结构等类别',
  `blocking` TINYINT NOT NULL COMMENT '是否阻止起报',
  `open_key` VARCHAR(191) NULL COMMENT '未解决时的去重键，解决时置空',
  `found_at` DATETIME(3) NOT NULL COMMENT '首次发现时间',
  `resolved_at` DATETIME(3) NULL COMMENT '解决时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_quality_issue_1 (`batch_id`, `open_key`),
  KEY ix_quality_issue_1 (`batch_id`, `resolved_at`),
  CONSTRAINT fk_quality_issue_batch_id FOREIGN KEY (`batch_id`) REFERENCES `import_batch` (`id`),
  CONSTRAINT ck_quality_issue_1 CHECK (blocking IN (0,1)),
  CONSTRAINT ck_quality_issue_2 CHECK ((resolved_at IS NULL)=(open_key IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='质控问题';

CREATE TABLE `model_version` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version_code` VARCHAR(64) NOT NULL COMMENT '模型版本标识',
  `artifact_ref` VARCHAR(512) NOT NULL COMMENT '制品地址及不可变版本标识',
  `registered_at` DATETIME(3) NOT NULL COMMENT '注册时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_model_version_1 (`version_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='模型版本';

CREATE TABLE `param_version` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `version_code` VARCHAR(64) NOT NULL COMMENT '参数版本，如 V1.0',
  `reason` VARCHAR(512) NOT NULL COMMENT '变更原因或率定依据',
  `created_at` DATETIME(3) NOT NULL COMMENT '创建时间',
  `k` DOUBLE NOT NULL COMMENT '蒸发皿折算系数',
  `wum` DOUBLE NOT NULL COMMENT '上层蓄水容量（mm）',
  `wlm` DOUBLE NOT NULL COMMENT '下层蓄水容量（mm）',
  `wdm` DOUBLE NOT NULL COMMENT '深层蓄水容量（mm）',
  `c` DOUBLE NOT NULL COMMENT '深层蒸散发系数',
  `b` DOUBLE NOT NULL COMMENT '蓄水容量曲线指数',
  `im` DOUBLE NOT NULL COMMENT '不透水面积比',
  `sm` DOUBLE NOT NULL COMMENT '自由水蓄水容量（mm）',
  `ex` DOUBLE NOT NULL COMMENT '自由水分布曲线指数',
  `ki` DOUBLE NOT NULL COMMENT '壤中流出流系数',
  `kg` DOUBLE NOT NULL COMMENT '地下水出流系数',
  `cs` DOUBLE NOT NULL COMMENT '地表径流消退系数',
  `ci` DOUBLE NOT NULL COMMENT '壤中流消退系数',
  `cg` DOUBLE NOT NULL COMMENT '地下水消退系数',
  `ke` DOUBLE NOT NULL COMMENT '河段传播时间（h）',
  `x` DOUBLE NOT NULL COMMENT '马斯京根楔蓄权重',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_param_version_1 (`version_code`),
  CONSTRAINT ck_param_version_1 CHECK (ki>=0 AND kg>=0 AND ki+kg<=1),
  CONSTRAINT ck_param_version_2 CHECK (wum>0 AND wlm>0 AND wdm>=0 AND sm>0),
  CONSTRAINT ck_param_version_3 CHECK (ke>0 AND x BETWEEN 0 AND 0.5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='参数版本';

CREATE TABLE `scheme` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` VARCHAR(48) NOT NULL COMMENT '方案编码',
  `revision` INT NOT NULL COMMENT '版本序号',
  `name` VARCHAR(100) NOT NULL COMMENT '方案名称',
  `model_id` BIGINT NOT NULL COMMENT '绑定的模型',
  `param_id` BIGINT NOT NULL COMMENT '绑定的参数',
  `source_ref` VARCHAR(128) NOT NULL COMMENT '数据源标识',
  `status` VARCHAR(16) NOT NULL COMMENT 'DRAFT 草稿、TRIAL 试用、ACTIVE 启用、DISABLED 停用',
  `regression` JSON NULL COMMENT '回归版本、逐场结果、结论及时间',
  `active_code` VARCHAR(48) NULL COMMENT '启用时等于 code，其余为空',
  `default_slot` TINYINT NULL COMMENT '默认方案填 1，其余为空',
  `created_at` DATETIME(3) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_scheme_1 (`code`, `revision`),
  UNIQUE KEY uk_scheme_2 (`active_code`),
  UNIQUE KEY uk_scheme_3 (`default_slot`),
  CONSTRAINT fk_scheme_model_id FOREIGN KEY (`model_id`) REFERENCES `model_version` (`id`),
  CONSTRAINT fk_scheme_param_id FOREIGN KEY (`param_id`) REFERENCES `param_version` (`id`),
  CONSTRAINT ck_scheme_1 CHECK (revision>0 AND status IN ('DRAFT','TRIAL','ACTIVE','DISABLED')),
  CONSTRAINT ck_scheme_2 CHECK ((status='ACTIVE' AND active_code IS NOT NULL AND active_code=code AND regression IS NOT NULL AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(regression,'$.verdict')),'')='PASS') OR (status<>'ACTIVE' AND active_code IS NULL)),
  CONSTRAINT ck_scheme_3 CHECK (default_slot IS NULL OR (default_slot=1 AND status='ACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='方案版本';

CREATE TABLE `job_def` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` VARCHAR(64) NOT NULL COMMENT '计划标识',
  `kind` VARCHAR(16) NOT NULL COMMENT '巡检、起报、催审、健康检查、日报',
  `scheme_id` BIGINT NULL COMMENT '预报方案版本',
  `event_id` BIGINT NULL COMMENT '演示场次',
  `cron_expr` VARCHAR(96) NOT NULL COMMENT 'Spring Cron 表达式',
  `zone_id` VARCHAR(64) NOT NULL COMMENT '时区标识',
  `enabled` TINYINT NOT NULL COMMENT '启用状态',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_job_def_1 (`code`),
  CONSTRAINT fk_job_def_scheme_id FOREIGN KEY (`scheme_id`) REFERENCES `scheme` (`id`),
  CONSTRAINT fk_job_def_event_id FOREIGN KEY (`event_id`) REFERENCES `flood_event` (`id`),
  CONSTRAINT ck_job_def_1 CHECK (kind IN ('QC','FORECAST','REMIND','HEALTH','REPORT')),
  CONSTRAINT ck_job_def_2 CHECK ((kind='FORECAST' AND scheme_id IS NOT NULL AND event_id IS NOT NULL) OR (kind<>'FORECAST' AND scheme_id IS NULL AND event_id IS NULL)),
  CONSTRAINT ck_job_def_3 CHECK (enabled IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='调度配置';

CREATE TABLE `job_run` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `job_id` BIGINT NOT NULL COMMENT '调度配置',
  `trigger_key` VARCHAR(128) NOT NULL COMMENT '触发键，定时使用计划时刻，立即执行使用请求号',
  `planned_at` DATETIME(3) NOT NULL COMMENT '计划时刻',
  `started_at` DATETIME(3) NULL COMMENT '实际开始时间',
  `ended_at` DATETIME(3) NULL COMMENT '结束时间',
  `status` VARCHAR(16) NOT NULL COMMENT 'WAITING、RUNNING、SUCCESS、FAILED',
  `details` JSON NULL COMMENT '健康采样、配置副本、执行摘要或异常原因',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_job_run_1 (`job_id`, `trigger_key`),
  KEY ix_job_run_1 (`planned_at`, `status`),
  CONSTRAINT fk_job_run_job_id FOREIGN KEY (`job_id`) REFERENCES `job_def` (`id`),
  CONSTRAINT ck_job_run_1 CHECK (status IN ('WAITING','RUNNING','SUCCESS','FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='调度执行';

CREATE TABLE `forecast_task` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `request_key` VARCHAR(128) NOT NULL COMMENT '带调用主体和操作范围的幂等键',
  `batch_id` BIGINT NOT NULL COMMENT '使用的数据批次',
  `scheme_id` BIGINT NOT NULL COMMENT '实际使用的方案修订版',
  `source_id` BIGINT NULL COMMENT '原任务，关联驳回重提、更正、重算、试验',
  `run_id` BIGINT NULL COMMENT '自动起报关联的调度执行',
  `kind` VARCHAR(16) NOT NULL COMMENT 'BUSINESS 业务、REPLAY 重算、COMPARE 对比',
  `status` VARCHAR(16) NOT NULL COMMENT '任务状态，见状态规则',
  `forecast_at` DATETIME(3) NOT NULL COMMENT '业务起报时刻',
  `created_at` DATETIME(3) NOT NULL COMMENT '系统受理时间',
  `started_at` DATETIME(3) NULL COMMENT '首次计算开始',
  `finished_at` DATETIME(3) NULL COMMENT '计算结束',
  `peak_q` DOUBLE NULL COMMENT '模拟洪峰（m³/s）',
  `peak_at` DATETIME(3) NULL COMMENT '峰现时间',
  `metrics` JSON NULL COMMENT 'DC、RMSE、洪峰和峰时误差或不可评价原因',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_forecast_task_1 (`request_key`),
  UNIQUE KEY uk_forecast_task_2 (`run_id`),
  KEY ix_forecast_task_1 (`batch_id`, `created_at`),
  KEY ix_forecast_task_2 (`scheme_id`, `created_at`),
  KEY ix_forecast_task_3 (`status`, `created_at`),
  CONSTRAINT fk_forecast_task_batch_id FOREIGN KEY (`batch_id`) REFERENCES `import_batch` (`id`),
  CONSTRAINT fk_forecast_task_scheme_id FOREIGN KEY (`scheme_id`) REFERENCES `scheme` (`id`),
  CONSTRAINT fk_forecast_task_source_id FOREIGN KEY (`source_id`) REFERENCES `forecast_task` (`id`),
  CONSTRAINT fk_forecast_task_run_id FOREIGN KEY (`run_id`) REFERENCES `job_run` (`id`),
  CONSTRAINT ck_forecast_task_1 CHECK (kind IN ('BUSINESS','REPLAY','COMPARE')),
  CONSTRAINT ck_forecast_task_2 CHECK (status IN ('QUEUED','RUNNING','FAILED','READY','REVIEW','REJECTED','ISSUED')),
  CONSTRAINT ck_forecast_task_3 CHECK (kind='BUSINESS' OR (source_id IS NOT NULL AND run_id IS NULL AND status IN ('QUEUED','RUNNING','FAILED','READY')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='预报任务';

CREATE TABLE `forecast_snapshot` (
  `task_id` BIGINT NOT NULL COMMENT '对应任务',
  `model_input` JSON NOT NULL COMMENT '实际计算请求，排除实测流量',
  `evaluation` JSON NOT NULL COMMENT '实测序列与有效性，仅供计算后评分',
  `provenance` JSON NOT NULL COMMENT '配置、阈值、修正依据和质控说明',
  `frozen_at` DATETIME(3) NOT NULL COMMENT '快照冻结时间',
  PRIMARY KEY (`task_id`),
  CONSTRAINT fk_forecast_snapshot_task_id FOREIGN KEY (`task_id`) REFERENCES `forecast_task` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='输入快照';

CREATE TABLE `forecast_point` (
  `task_id` BIGINT NOT NULL COMMENT '预报任务',
  `point_at` DATETIME(3) NOT NULL COMMENT '模拟时刻',
  `simulated_q` DOUBLE NOT NULL COMMENT '模拟流量（m³/s）',
  `reference_q` DOUBLE NULL COMMENT '该次评分所用的有效实测流量（m³/s）',
  PRIMARY KEY (`task_id`, `point_at`),
  CONSTRAINT fk_forecast_point_task_id FOREIGN KEY (`task_id`) REFERENCES `forecast_task` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='过程线点';

CREATE TABLE `product` (
  `task_id` BIGINT NOT NULL COMMENT '唯一业务任务',
  `product_no` VARCHAR(64) NOT NULL COMMENT '对外产品编号',
  `signed_by` BIGINT NOT NULL COMMENT '签发值班长',
  `signed_at` DATETIME(3) NOT NULL COMMENT '签发时间',
  `content` JSON NOT NULL COMMENT '发布时的完整产品，包括过程线、风险和质量说明',
  PRIMARY KEY (`task_id`),
  UNIQUE KEY uk_product_1 (`product_no`),
  KEY ix_product_1 (`signed_at`),
  CONSTRAINT fk_product_task_id FOREIGN KEY (`task_id`) REFERENCES `forecast_task` (`id`),
  CONSTRAINT fk_product_signed_by FOREIGN KEY (`signed_by`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='签发产品';

CREATE TABLE `warning` (
  `task_id` BIGINT NOT NULL COMMENT '超警业务任务',
  `severity` VARCHAR(16) NOT NULL COMMENT 'ALERT 警戒、GUARANTEE 保证流量',
  `created_at` DATETIME(3) NOT NULL COMMENT '预警时间',
  `handled_at` DATETIME(3) NULL COMMENT '处理时间，处理人及意见见审计',
  PRIMARY KEY (`task_id`),
  KEY ix_warning_1 (`created_at`, `severity`),
  CONSTRAINT fk_warning_task_id FOREIGN KEY (`task_id`) REFERENCES `forecast_task` (`id`),
  CONSTRAINT ck_warning_1 CHECK (severity IN ('ALERT','GUARANTEE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='洪水预警';

CREATE TABLE `inbox` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT NOT NULL COMMENT '目标收件人',
  `event_key` VARCHAR(160) NOT NULL COMMENT '事件唯一键，含业务类型和来源编号',
  `body` JSON NOT NULL COMMENT '标题、内容、来源及跳转信息',
  `created_at` DATETIME(3) NOT NULL COMMENT '入箱时间',
  `read_at` DATETIME(3) NULL COMMENT '已读时间，未读为空',
  PRIMARY KEY (`id`),
  UNIQUE KEY uk_inbox_1 (`user_id`, `event_key`),
  KEY ix_inbox_1 (`user_id`, `read_at`, `created_at`),
  CONSTRAINT fk_inbox_user_id FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内消息';

CREATE TABLE `audit_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `actor_id` BIGINT NULL COMMENT '操作用户，系统执行时为空',
  `task_id` BIGINT NULL COMMENT '关联预报任务',
  `object_type` VARCHAR(40) NOT NULL COMMENT '对象类型',
  `object_key` VARCHAR(128) NOT NULL COMMENT '对象主键或复合标识',
  `action_code` VARCHAR(40) NOT NULL COMMENT '操作类别',
  `reason` VARCHAR(512) NULL COMMENT '变更、驳回、失败或回滚原因',
  `detail` JSON NOT NULL COMMENT '操作身份、请求号、前后值、重试序号、状态差异',
  `occurred_at` DATETIME(3) NOT NULL COMMENT '发生时间',
  PRIMARY KEY (`id`),
  KEY ix_audit_log_1 (`task_id`, `occurred_at`),
  KEY ix_audit_log_2 (`actor_id`, `occurred_at`),
  KEY ix_audit_log_3 (`object_type`, `object_key`, `occurred_at`),
  KEY ix_audit_log_4 (`occurred_at`),
  CONSTRAINT fk_audit_log_actor_id FOREIGN KEY (`actor_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT fk_audit_log_task_id FOREIGN KEY (`task_id`) REFERENCES `forecast_task` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='操作审计';

CREATE TABLE `daily_report` (
  `run_id` BIGINT NOT NULL COMMENT '生成本报告的执行记录',
  `report_date` DATE NOT NULL COMMENT '报表日期',
  `window_start` DATETIME(3) NOT NULL COMMENT '统计开始',
  `window_end` DATETIME(3) NOT NULL COMMENT '统计截止',
  `metrics` JSON NOT NULL COMMENT '到报、缺测、任务、预警和健康指标，含分子分母',
  PRIMARY KEY (`run_id`),
  KEY ix_daily_report_1 (`report_date`),
  CONSTRAINT fk_daily_report_run_id FOREIGN KEY (`run_id`) REFERENCES `job_run` (`id`),
  CONSTRAINT ck_daily_report_1 CHECK (window_end>window_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='监控日报';
