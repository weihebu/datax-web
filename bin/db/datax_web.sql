/*
 DataX-Web PostgreSQL Database Initialization Script
 Target Server Type : PostgreSQL 12+
 Encoding           : UTF8
*/

-- ----------------------------
-- 1. Table structure for job_group
-- ----------------------------
DROP TABLE IF EXISTS job_group;
CREATE TABLE job_group (
  id SERIAL NOT NULL,
  app_name VARCHAR(64) NOT NULL,
  title VARCHAR(32) NOT NULL,
  "order" INTEGER NOT NULL DEFAULT 0,
  address_type SMALLINT NOT NULL DEFAULT 0,
  address_list VARCHAR(512) DEFAULT NULL,
  CONSTRAINT pk_job_group PRIMARY KEY (id)
);

COMMENT ON COLUMN job_group.app_name IS '执行器AppName';
COMMENT ON COLUMN job_group.title IS '执行器名称';
COMMENT ON COLUMN job_group."order" IS '排序';
COMMENT ON COLUMN job_group.address_type IS '执行器地址类型：0=自动注册、1=手动录入';
COMMENT ON COLUMN job_group.address_list IS '执行器地址列表，多地址逗号分隔';

INSERT INTO job_group (id, app_name, title, "order", address_type, address_list)
VALUES (1, 'datax-executor', 'datax执行器', 1, 0, NULL);

-- ----------------------------
-- 2. Table structure for job_info
-- ----------------------------
DROP TABLE IF EXISTS job_info;
CREATE TABLE job_info (
  id SERIAL NOT NULL,
  job_group INTEGER NOT NULL,
  job_cron VARCHAR(128) NOT NULL,
  job_desc VARCHAR(255) NOT NULL,
  project_id INTEGER DEFAULT NULL,
  add_time TIMESTAMP(0) DEFAULT NULL,
  update_time TIMESTAMP(0) DEFAULT NULL,
  user_id INTEGER NOT NULL,
  alarm_email VARCHAR(255) DEFAULT NULL,
  executor_route_strategy VARCHAR(50) DEFAULT NULL,
  executor_handler VARCHAR(255) DEFAULT NULL,
  executor_param VARCHAR(512) DEFAULT NULL,
  executor_block_strategy VARCHAR(50) DEFAULT NULL,
  executor_timeout INTEGER NOT NULL DEFAULT 0,
  executor_fail_retry_count INTEGER NOT NULL DEFAULT 0,
  glue_type VARCHAR(50) NOT NULL,
  glue_source TEXT DEFAULT NULL,
  glue_remark VARCHAR(128) DEFAULT NULL,
  glue_updatetime TIMESTAMP(0) DEFAULT NULL,
  child_jobid VARCHAR(255) DEFAULT NULL,
  trigger_status SMALLINT NOT NULL DEFAULT 0,
  trigger_last_time BIGINT NOT NULL DEFAULT 0,
  trigger_next_time BIGINT NOT NULL DEFAULT 0,
  job_json TEXT DEFAULT NULL,
  replace_param VARCHAR(100) DEFAULT NULL,
  jvm_param VARCHAR(200) DEFAULT NULL,
  inc_start_time TIMESTAMP(0) DEFAULT NULL,
  partition_info VARCHAR(100) DEFAULT NULL,
  last_handle_code INTEGER DEFAULT 0,
  replace_param_type VARCHAR(255) DEFAULT NULL,
  reader_table VARCHAR(255) DEFAULT NULL,
  primary_key VARCHAR(50) DEFAULT NULL,
  inc_start_id BIGINT DEFAULT NULL,
  increment_type SMALLINT DEFAULT 0,
  datasource_id BIGINT DEFAULT NULL,
  CONSTRAINT pk_job_info PRIMARY KEY (id)
);

COMMENT ON COLUMN job_info.job_group IS '执行器主键ID';
COMMENT ON COLUMN job_info.job_cron IS '任务执行CRON';
COMMENT ON COLUMN job_info.project_id IS '所属项目id';
COMMENT ON COLUMN job_info.user_id IS '修改用户';
COMMENT ON COLUMN job_info.alarm_email IS '报警邮件';
COMMENT ON COLUMN job_info.executor_route_strategy IS '执行器路由策略';
COMMENT ON COLUMN job_info.executor_handler IS '执行器任务handler';
COMMENT ON COLUMN job_info.executor_param IS '执行器任务参数';
COMMENT ON COLUMN job_info.executor_block_strategy IS '阻塞处理策略';
COMMENT ON COLUMN job_info.executor_timeout IS '任务执行超时时间，单位分钟';
COMMENT ON COLUMN job_info.executor_fail_retry_count IS '失败重试次数';
COMMENT ON COLUMN job_info.glue_type IS 'GLUE类型';
COMMENT ON COLUMN job_info.glue_source IS 'GLUE源代码';
COMMENT ON COLUMN job_info.glue_remark IS 'GLUE备注';
COMMENT ON COLUMN job_info.glue_updatetime IS 'GLUE更新时间';
COMMENT ON COLUMN job_info.child_jobid IS '子任务ID，多个逗号分隔';
COMMENT ON COLUMN job_info.trigger_status IS '调度状态：0-停止，1-运行';
COMMENT ON COLUMN job_info.trigger_last_time IS '上次调度时间';
COMMENT ON COLUMN job_info.trigger_next_time IS '下次调度时间';
COMMENT ON COLUMN job_info.job_json IS 'datax运行脚本';
COMMENT ON COLUMN job_info.replace_param IS '动态参数';
COMMENT ON COLUMN job_info.jvm_param IS 'jvm参数';
COMMENT ON COLUMN job_info.inc_start_time IS '增量初始时间';
COMMENT ON COLUMN job_info.partition_info IS '分区信息';
COMMENT ON COLUMN job_info.last_handle_code IS '最近一次执行状态';
COMMENT ON COLUMN job_info.replace_param_type IS '增量时间格式';
COMMENT ON COLUMN job_info.reader_table IS 'reader表名称';
COMMENT ON COLUMN job_info.primary_key IS '增量表主键';
COMMENT ON COLUMN job_info.inc_start_id IS '增量初始id';
COMMENT ON COLUMN job_info.increment_type IS '增量类型';
COMMENT ON COLUMN job_info.datasource_id IS '数据源id';

-- ----------------------------
-- 3. Table structure for job_jdbc_datasource
-- ----------------------------
DROP TABLE IF EXISTS job_jdbc_datasource;
CREATE TABLE job_jdbc_datasource (
  id BIGSERIAL NOT NULL,
  datasource_name VARCHAR(200) NOT NULL,
  datasource VARCHAR(45) NOT NULL,
  datasource_group VARCHAR(200) DEFAULT 'Default',
  database_name VARCHAR(45) DEFAULT NULL,
  jdbc_username VARCHAR(100) DEFAULT NULL,
  jdbc_password VARCHAR(200) DEFAULT NULL,
  jdbc_url VARCHAR(500) NOT NULL,
  jdbc_driver_class VARCHAR(200) DEFAULT NULL,
  zk_adress VARCHAR(200) DEFAULT NULL,
  status SMALLINT NOT NULL DEFAULT 1,
  create_by VARCHAR(20) DEFAULT NULL,
  create_date TIMESTAMP(0) DEFAULT CURRENT_TIMESTAMP(0),
  update_by VARCHAR(20) DEFAULT NULL,
  update_date TIMESTAMP(0) DEFAULT NULL,
  comments VARCHAR(1000) DEFAULT NULL,
  CONSTRAINT pk_job_jdbc_datasource PRIMARY KEY (id)
);

COMMENT ON TABLE job_jdbc_datasource IS 'jdbc数据源配置';
COMMENT ON COLUMN job_jdbc_datasource.id IS '自增主键';
COMMENT ON COLUMN job_jdbc_datasource.datasource_name IS '数据源名称';
COMMENT ON COLUMN job_jdbc_datasource.datasource IS '数据源';
COMMENT ON COLUMN job_jdbc_datasource.datasource_group IS '数据源分组';
COMMENT ON COLUMN job_jdbc_datasource.database_name IS '数据库名';
COMMENT ON COLUMN job_jdbc_datasource.jdbc_username IS '用户名';
COMMENT ON COLUMN job_jdbc_datasource.jdbc_password IS '密码';
COMMENT ON COLUMN job_jdbc_datasource.jdbc_url IS 'jdbc url';
COMMENT ON COLUMN job_jdbc_datasource.jdbc_driver_class IS 'jdbc驱动类';
COMMENT ON COLUMN job_jdbc_datasource.status IS '状态：0删除 1启用 2禁用';
COMMENT ON COLUMN job_jdbc_datasource.create_by IS '创建人';
COMMENT ON COLUMN job_jdbc_datasource.create_date IS '创建时间';
COMMENT ON COLUMN job_jdbc_datasource.update_by IS '更新人';
COMMENT ON COLUMN job_jdbc_datasource.update_date IS '更新时间';
COMMENT ON COLUMN job_jdbc_datasource.comments IS '备注';

-- ----------------------------
-- 4. Table structure for job_lock
-- ----------------------------
DROP TABLE IF EXISTS job_lock;
CREATE TABLE job_lock (
  lock_name VARCHAR(50) NOT NULL,
  CONSTRAINT pk_job_lock PRIMARY KEY (lock_name)
);

COMMENT ON COLUMN job_lock.lock_name IS '锁名称';

INSERT INTO job_lock (lock_name) VALUES ('schedule_lock');

-- ----------------------------
-- 5. Table structure for job_log
-- ----------------------------
DROP TABLE IF EXISTS job_log;
CREATE TABLE job_log (
  id BIGSERIAL NOT NULL,
  job_group INTEGER NOT NULL,
  job_id INTEGER NOT NULL,
  job_desc VARCHAR(255) DEFAULT NULL,
  executor_address VARCHAR(255) DEFAULT NULL,
  executor_handler VARCHAR(255) DEFAULT NULL,
  executor_param VARCHAR(512) DEFAULT NULL,
  executor_sharding_param VARCHAR(20) DEFAULT NULL,
  executor_fail_retry_count INTEGER DEFAULT 0,
  trigger_time TIMESTAMP(0) DEFAULT NULL,
  trigger_code INTEGER NOT NULL,
  trigger_msg TEXT DEFAULT NULL,
  handle_time TIMESTAMP(0) DEFAULT NULL,
  handle_code INTEGER NOT NULL,
  handle_msg TEXT DEFAULT NULL,
  alarm_status SMALLINT NOT NULL DEFAULT 0,
  process_id VARCHAR(20) DEFAULT NULL,
  max_id BIGINT DEFAULT NULL,
  CONSTRAINT pk_job_log PRIMARY KEY (id)
);

CREATE INDEX i_trigger_time ON job_log (trigger_time);
CREATE INDEX i_handle_code ON job_log (handle_code);
CREATE INDEX i_alarm_status ON job_log (alarm_status) WHERE alarm_status IN (0, 3);

COMMENT ON COLUMN job_log.job_group IS '执行器主键ID';
COMMENT ON COLUMN job_log.job_id IS '任务，主键ID';
COMMENT ON COLUMN job_log.executor_address IS '执行器地址，本次执行的地址';
COMMENT ON COLUMN job_log.executor_handler IS '执行器任务handler';
COMMENT ON COLUMN job_log.executor_param IS '执行器任务参数';
COMMENT ON COLUMN job_log.executor_sharding_param IS '执行器任务分片参数，格式如 1/2';
COMMENT ON COLUMN job_log.executor_fail_retry_count IS '失败重试次数';
COMMENT ON COLUMN job_log.trigger_time IS '调度-时间';
COMMENT ON COLUMN job_log.trigger_code IS '调度-结果';
COMMENT ON COLUMN job_log.trigger_msg IS '调度-日志';
COMMENT ON COLUMN job_log.handle_time IS '执行-时间';
COMMENT ON COLUMN job_log.handle_code IS '执行-状态';
COMMENT ON COLUMN job_log.handle_msg IS '执行-日志';
COMMENT ON COLUMN job_log.alarm_status IS '告警状态：0-默认、-1=锁定状态、1-无需告警、2-告警成功、3-告警失败';
COMMENT ON COLUMN job_log.process_id IS 'datax进程Id';
COMMENT ON COLUMN job_log.max_id IS '增量表max id';

-- ----------------------------
-- 6. Table structure for job_log_report
-- ----------------------------
DROP TABLE IF EXISTS job_log_report;
CREATE TABLE job_log_report (
  id SERIAL NOT NULL,
  trigger_day TIMESTAMP(0) DEFAULT NULL,
  running_count INTEGER NOT NULL DEFAULT 0,
  suc_count INTEGER NOT NULL DEFAULT 0,
  fail_count INTEGER NOT NULL DEFAULT 0,
  CONSTRAINT pk_job_log_report PRIMARY KEY (id)
);

CREATE UNIQUE INDEX i_trigger_day ON job_log_report (trigger_day);

COMMENT ON COLUMN job_log_report.trigger_day IS '调度-时间';
COMMENT ON COLUMN job_log_report.running_count IS '运行中-日志数量';
COMMENT ON COLUMN job_log_report.suc_count IS '执行成功-日志数量';
COMMENT ON COLUMN job_log_report.fail_count IS '执行失败-日志数量';

INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (20, '2019-12-07 00:00:00', 0, 0, 0);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (21, '2019-12-10 00:00:00', 77, 52, 23);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (22, '2019-12-11 00:00:00', 9, 2, 11);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (23, '2019-12-13 00:00:00', 9, 48, 74);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (24, '2019-12-12 00:00:00', 10, 8, 30);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (25, '2019-12-14 00:00:00', 78, 45, 66);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (26, '2019-12-15 00:00:00', 24, 76, 9);
INSERT INTO job_log_report (id, trigger_day, running_count, suc_count, fail_count) VALUES (27, '2019-12-16 00:00:00', 23, 85, 10);

-- ----------------------------
-- 7. Table structure for job_logglue
-- ----------------------------
DROP TABLE IF EXISTS job_logglue;
CREATE TABLE job_logglue (
  id SERIAL NOT NULL,
  job_id INTEGER NOT NULL,
  glue_type VARCHAR(50) DEFAULT NULL,
  glue_source TEXT DEFAULT NULL,
  glue_remark VARCHAR(128) NOT NULL,
  add_time TIMESTAMP(0) DEFAULT NULL,
  update_time TIMESTAMP(0) DEFAULT NULL,
  CONSTRAINT pk_job_logglue PRIMARY KEY (id)
);

COMMENT ON COLUMN job_logglue.job_id IS '任务，主键ID';
COMMENT ON COLUMN job_logglue.glue_type IS 'GLUE类型';
COMMENT ON COLUMN job_logglue.glue_source IS 'GLUE源代码';
COMMENT ON COLUMN job_logglue.glue_remark IS 'GLUE备注';

-- ----------------------------
-- 8. Table structure for job_registry
-- ----------------------------
DROP TABLE IF EXISTS job_registry;
CREATE TABLE job_registry (
  id SERIAL NOT NULL,
  registry_group VARCHAR(50) NOT NULL,
  registry_key VARCHAR(191) NOT NULL,
  registry_value VARCHAR(191) NOT NULL,
  cpu_usage DOUBLE PRECISION DEFAULT NULL,
  memory_usage DOUBLE PRECISION DEFAULT NULL,
  load_average DOUBLE PRECISION DEFAULT NULL,
  update_time TIMESTAMP(0) DEFAULT NULL,
  CONSTRAINT pk_job_registry PRIMARY KEY (id)
);

CREATE INDEX i_g_k_v ON job_registry (registry_group, registry_key, registry_value);

-- ----------------------------
-- 9. Table structure for job_user
-- ----------------------------
DROP TABLE IF EXISTS job_user;
CREATE TABLE job_user (
  id SERIAL NOT NULL,
  username VARCHAR(50) NOT NULL,
  password VARCHAR(100) NOT NULL,
  role VARCHAR(50) DEFAULT NULL,
  permission VARCHAR(255) DEFAULT NULL,
  CONSTRAINT pk_job_user PRIMARY KEY (id)
);

CREATE UNIQUE INDEX i_username ON job_user (username);

COMMENT ON COLUMN job_user.username IS '账号';
COMMENT ON COLUMN job_user.password IS '密码';
COMMENT ON COLUMN job_user.role IS '角色：0-普通用户、1-管理员';
COMMENT ON COLUMN job_user.permission IS '权限：执行器ID列表，多个逗号分割';

INSERT INTO job_user (id, username, password, role, permission)
VALUES (1, 'admin', '$2a$10$2KCqRbra0Yn2TwvkZxtfLuWuUP5KyCWsljO/ci5pLD27pqR3TV1vy', 'ROLE_ADMIN', NULL);

-- ----------------------------
-- 10. Table structure for job_template
-- ----------------------------
DROP TABLE IF EXISTS job_template;
CREATE TABLE job_template (
  id SERIAL NOT NULL,
  job_group INTEGER NOT NULL,
  job_cron VARCHAR(128) NOT NULL,
  job_desc VARCHAR(255) NOT NULL,
  add_time TIMESTAMP(0) DEFAULT NULL,
  update_time TIMESTAMP(0) DEFAULT NULL,
  user_id INTEGER NOT NULL,
  alarm_email VARCHAR(255) DEFAULT NULL,
  executor_route_strategy VARCHAR(50) DEFAULT NULL,
  executor_handler VARCHAR(255) DEFAULT NULL,
  executor_param VARCHAR(512) DEFAULT NULL,
  executor_block_strategy VARCHAR(50) DEFAULT NULL,
  executor_timeout INTEGER NOT NULL DEFAULT 0,
  executor_fail_retry_count INTEGER NOT NULL DEFAULT 0,
  glue_type VARCHAR(50) NOT NULL,
  glue_source TEXT DEFAULT NULL,
  glue_remark VARCHAR(128) DEFAULT NULL,
  glue_updatetime TIMESTAMP(0) DEFAULT NULL,
  child_jobid VARCHAR(255) DEFAULT NULL,
  trigger_last_time BIGINT NOT NULL DEFAULT 0,
  trigger_next_time BIGINT NOT NULL DEFAULT 0,
  job_json TEXT DEFAULT NULL,
  jvm_param VARCHAR(200) DEFAULT NULL,
  project_id INTEGER DEFAULT NULL,
  CONSTRAINT pk_job_template PRIMARY KEY (id)
);

COMMENT ON COLUMN job_template.job_group IS '执行器主键ID';
COMMENT ON COLUMN job_template.job_cron IS '任务执行CRON';
COMMENT ON COLUMN job_template.user_id IS '修改用户';
COMMENT ON COLUMN job_template.alarm_email IS '报警邮件';
COMMENT ON COLUMN job_template.executor_route_strategy IS '执行器路由策略';
COMMENT ON COLUMN job_template.executor_handler IS '执行器任务handler';
COMMENT ON COLUMN job_template.executor_param IS '执行器参数';
COMMENT ON COLUMN job_template.executor_block_strategy IS '阻塞处理策略';
COMMENT ON COLUMN job_template.executor_timeout IS '任务执行超时时间，单位秒';
COMMENT ON COLUMN job_template.executor_fail_retry_count IS '失败重试次数';
COMMENT ON COLUMN job_template.glue_type IS 'GLUE类型';
COMMENT ON COLUMN job_template.glue_source IS 'GLUE源代码';
COMMENT ON COLUMN job_template.glue_remark IS 'GLUE备注';
COMMENT ON COLUMN job_template.glue_updatetime IS 'GLUE更新时间';
COMMENT ON COLUMN job_template.child_jobid IS '子任务ID，多个逗号分隔';
COMMENT ON COLUMN job_template.trigger_last_time IS '上次调度时间';
COMMENT ON COLUMN job_template.trigger_next_time IS '下次调度时间';
COMMENT ON COLUMN job_template.job_json IS 'datax运行脚本';
COMMENT ON COLUMN job_template.jvm_param IS 'jvm参数';
COMMENT ON COLUMN job_template.project_id IS '所属项目Id';

-- ----------------------------
-- 11. Table structure for job_permission
-- ----------------------------
DROP TABLE IF EXISTS job_permission;
CREATE TABLE job_permission (
  id SERIAL NOT NULL,
  name VARCHAR(50) NOT NULL,
  description VARCHAR(64) DEFAULT NULL,
  url VARCHAR(255) DEFAULT NULL,
  pid INTEGER DEFAULT NULL,
  CONSTRAINT pk_job_permission PRIMARY KEY (id)
);

COMMENT ON COLUMN job_permission.id IS '主键';
COMMENT ON COLUMN job_permission.name IS '权限名';
COMMENT ON COLUMN job_permission.description IS '权限描述';

-- ----------------------------
-- 12. Table structure for job_project
-- ----------------------------
DROP TABLE IF EXISTS job_project;
CREATE TABLE job_project (
  id SERIAL NOT NULL,
  name VARCHAR(100) DEFAULT NULL,
  description VARCHAR(200) DEFAULT NULL,
  user_id INTEGER DEFAULT NULL,
  flag BOOLEAN NOT NULL DEFAULT TRUE,
  create_time TIMESTAMP(0) DEFAULT CURRENT_TIMESTAMP(0),
  update_time TIMESTAMP(0) DEFAULT CURRENT_TIMESTAMP(0),
  CONSTRAINT pk_job_project PRIMARY KEY (id)
);

COMMENT ON COLUMN job_project.id IS 'key';
COMMENT ON COLUMN job_project.name IS 'project name';
COMMENT ON COLUMN job_project.user_id IS 'creator id';
COMMENT ON COLUMN job_project.flag IS 'false not available, true available';
COMMENT ON COLUMN job_project.create_time IS 'create time';
COMMENT ON COLUMN job_project.update_time IS 'update time';

-- ----------------------------
-- Synchronize sequences after explicit ID inserts
-- ----------------------------
SELECT setval(pg_get_serial_sequence('job_group', 'id'), COALESCE((SELECT MAX(id) FROM job_group), 1), true);
SELECT setval(pg_get_serial_sequence('job_log_report', 'id'), COALESCE((SELECT MAX(id) FROM job_log_report), 1), true);
SELECT setval(pg_get_serial_sequence('job_user', 'id'), COALESCE((SELECT MAX(id) FROM job_user), 1), true);
