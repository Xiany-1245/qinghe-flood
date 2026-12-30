-- 在 qinghe_flood 中手动执行。只补缺失的基础数据，保留已修改的配置。
-- 数据来源为一期 basin_info.csv 和 events_index.csv，站点编码及预警阈值沿用业务接口约定。
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO basin (code, name, area_km2, step_hours, warn_q, guarantee_q, config)
SELECT 'QINGHE', '青河流域', 2000, 6, 500, 900,
       JSON_OBJECT('outlet', '青河水文站', 'reservoir', '青河水库（流域中游）',
                   'conversionFactor', 92.6, 'evaporationWeights', JSON_ARRAY(0.15, 0.35, 0.35, 0.15),
                   'routing', '三水源均为线性水库（CS/CI/CG）')
FROM (SELECT 1) AS seed
LEFT JOIN basin b ON b.code = 'QINGHE'
WHERE b.id IS NULL;

SET @basin_id = (SELECT id FROM basin WHERE code = 'QINGHE');

INSERT INTO station (basin_id, code, name, kind, weight)
SELECT @basin_id, s.code, s.name, s.kind, s.weight
FROM (
    SELECT 'QL' AS code, '青岭' AS name, 'RAIN' AS kind, 0.22 AS weight
    UNION ALL SELECT 'SL', '石林', 'RAIN', 0.18
    UNION ALL SELECT 'XK', '溪口', 'RAIN', 0.15
    UNION ALL SELECT 'LT', '龙潭', 'RAIN', 0.17
    UNION ALL SELECT 'BS', '白沙', 'RAIN', 0.13
    UNION ALL SELECT 'MX', '梅溪', 'RAIN', 0.15
    UNION ALL SELECT 'QH', '青河水文站', 'GAUGE', NULL
) s
LEFT JOIN station old ON old.basin_id = @basin_id AND old.code = s.code
WHERE old.id IS NULL;

-- 四场洪水仅初始下层土壤含水量 WL 不同。
INSERT INTO flood_event (basin_id, code, purpose, start_at, end_at, period_count, initial_state)
SELECT @basin_id, e.code, e.purpose, e.start_at, e.end_at, 40,
       JSON_OBJECT('WU', 20.0, 'WL', e.wl, 'WD', 0.0, 'S', 25.0,
                   'QS', 0.5, 'QI', 3.0, 'QG', 6.0)
FROM (
    SELECT 'event1' AS code, 'CALIBRATION' AS purpose,
           '2023-06-22 00:00' AS start_at, '2023-07-01 18:00' AS end_at, 1.8 AS wl
    UNION ALL SELECT 'event2', 'CALIBRATION', '2023-07-16 00:00', '2023-07-25 18:00', 24.3
    UNION ALL SELECT 'event3', 'CALIBRATION', '2023-08-04 00:00', '2023-08-13 18:00', 39.0
    UNION ALL SELECT 'event4', 'VALIDATION',  '2023-08-27 00:00', '2023-09-05 18:00', 13.2
) e
LEFT JOIN flood_event old ON old.basin_id = @basin_id AND old.code = e.code
WHERE old.id IS NULL;

COMMIT;
