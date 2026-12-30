# 青河流域洪水预报系统 · 二期

[![Qinghe CI](https://github.com/Xiany-1245/qinghe-flood/actions/workflows/ci.yml/badge.svg?branch=phase2)](https://github.com/Xiany-1245/qinghe-flood/actions/workflows/ci.yml)

本项目为课程实践作业，仅供教学与学习交流使用。青河流域为虚构流域，观测数据用于模拟值班流程，不适用于实际防汛决策。第 1～3 场用于率定，第 4 场只做独立检验。系统内签发只写入本地产品表，不对外发布。

## 启动

进入含 compose.yaml 的 qinghe-flood 目录。准备 Docker Engine 和支持多阶段构建、服务依赖条件的 Compose v2，首次构建需要访问镜像仓库、Maven 和 npm。

```sh
docker compose up --build -d
```

等待业务服务就绪，打开 http://127.0.0.1:18088/ 。访问 http://127.0.0.1:18088/health 应返回 UP。首次启动会在独立数据卷中创建 21 张表、青河流域、站点、4 场洪水、默认方案、试用方案和三个演示账号。没有预先签发的产品。只绑定本机回环地址。

| 账号 | 初始密码 | 操作 |
| --- | --- | --- |
| forecaster | 123456 | 导入、修正、起报、提审、重算 |
| leader | 123456 | 审核、驳回、签发、查记录 |
| admin | 123456 | 账号、阈值、方案、调度、监控和日报 |

仅供本机课堂演示。可在首次启动前用环境变量 DEMO_PASSWORD 改演示初始密码，WEB_PORT 改端口。已有用户不会随环境变量重置。数据库口令、模型令牌和 JWT 密钥在首次启动时随机生成并保存在卷内。

## 从空库完成一次签发

1. 预报员打开“观测数据”，选 event4，导入 [event4.csv](flood-engine/src/test/resources/events/event4.csv)。核对 40 个时段、批次可用。
2. 打开“洪水预报”里的“手动起报”，选刚导入的批次、青河流域标准预报方案，起报时间 2023-08-27 00:00。确认起报，等状态变成待提交。
3. 核对模拟洪峰 407.01 m³/s、实测洪峰 403.00 m³/s、DC 0.9985，提交审核。
4. 用独立浏览器窗口登录 leader，查看待审核任务，确认签发。回到预报员窗口查看消息和预报产品，按本次实际产品号追溯。
5. 打开原任务选择“原样重算”，在“结果对比”核对 40 个时段、0 个差异。看参数影响时改用 event1，对比 V0.1 和 V1.0。

## 目录

- flood-web 为 Vue 3、Element Plus 和 ECharts 前端。开发端口 5173，代理 /api、/health 和 /ws。
- flood-server 为 Spring Boot + MyBatis 业务服务，内部端口 8080。flood-model-service 独立运行于 8081，经 HTTP 调用，复用 flood-engine。flood-common 与 flood-pojo 提供共享类型。
- deploy 包含建表、基础数据、Nginx 配置。contracts 包含业务和模型两份 OpenAPI。ci 包含路由核对和浏览器验收脚本。
- flood-engine/src/test/resources/events 包含 4 场观测和异常样本。regression 位于同级目录，results 包含一期检验结果。

## 验证范围

本机已验证空库建表、源码构建、Java 测试、前端构建和浏览器签发重算。Docker Desktop 4.103.0 已通过构建、空库启动、175 项容器内测试和浏览器流程，停启后仍能查询签发产品。每次推送和提交拉取请求时，GitHub Actions 都会在独立环境中运行测试。CI 仅在一次性独立环境中使用，包含签发写入。不要指向日常演示库。
