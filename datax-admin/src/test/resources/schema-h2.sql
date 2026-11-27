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

INSERT INTO job_group (app_name, title, "order", address_type, address_list)
VALUES ('datax-executor', 'datax执行器', 1, 0, NULL);

DROP TABLE IF EXISTS job_info;
CREATE TABLE job_info (
  id SERIAL NOT NULL,
  job_group INTEGER NOT NULL,
  job_cron VARCHAR(128) NOT NULL,
  job_desc VARCHAR(255) NOT NULL,
  project_id INTEGER DEFAULT NULL,
  add_time TIMESTAMP DEFAULT NULL,
  update_time TIMESTAMP DEFAULT NULL,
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
  glue_updatetime TIMESTAMP DEFAULT NULL,
  child_jobid VARCHAR(255) DEFAULT NULL,
  trigger_status SMALLINT NOT NULL DEFAULT 0,
  trigger_last_time BIGINT NOT NULL DEFAULT 0,
  trigger_next_time BIGINT NOT NULL DEFAULT 0,
  job_json TEXT DEFAULT NULL,
  replace_param VARCHAR(100) DEFAULT NULL,
  jvm_param VARCHAR(200) DEFAULT NULL,
  inc_start_time TIMESTAMP DEFAULT NULL,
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
  create_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  update_by VARCHAR(20) DEFAULT NULL,
  update_date TIMESTAMP DEFAULT NULL,
  comments VARCHAR(1000) DEFAULT NULL,
  CONSTRAINT pk_job_jdbc_datasource PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_lock;
CREATE TABLE job_lock (
  lock_name VARCHAR(50) NOT NULL,
  CONSTRAINT pk_job_lock PRIMARY KEY (lock_name)
);

INSERT INTO job_lock (lock_name) VALUES ('schedule_lock');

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
  trigger_time TIMESTAMP DEFAULT NULL,
  trigger_code INTEGER NOT NULL,
  trigger_msg TEXT DEFAULT NULL,
  handle_time TIMESTAMP DEFAULT NULL,
  handle_code INTEGER NOT NULL,
  handle_msg TEXT DEFAULT NULL,
  alarm_status SMALLINT NOT NULL DEFAULT 0,
  process_id VARCHAR(20) DEFAULT NULL,
  max_id BIGINT DEFAULT NULL,
  CONSTRAINT pk_job_log PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_log_report;
CREATE TABLE job_log_report (
  id SERIAL NOT NULL,
  trigger_day TIMESTAMP DEFAULT NULL,
  running_count INTEGER NOT NULL DEFAULT 0,
  suc_count INTEGER NOT NULL DEFAULT 0,
  fail_count INTEGER NOT NULL DEFAULT 0,
  CONSTRAINT pk_job_log_report PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_logglue;
CREATE TABLE job_logglue (
  id SERIAL NOT NULL,
  job_id INTEGER NOT NULL,
  glue_type VARCHAR(50) DEFAULT NULL,
  glue_source TEXT DEFAULT NULL,
  glue_remark VARCHAR(128) NOT NULL,
  add_time TIMESTAMP DEFAULT NULL,
  update_time TIMESTAMP DEFAULT NULL,
  CONSTRAINT pk_job_logglue PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_registry;
CREATE TABLE job_registry (
  id SERIAL NOT NULL,
  registry_group VARCHAR(50) NOT NULL,
  registry_key VARCHAR(191) NOT NULL,
  registry_value VARCHAR(191) NOT NULL,
  cpu_usage DOUBLE PRECISION DEFAULT NULL,
  memory_usage DOUBLE PRECISION DEFAULT NULL,
  load_average DOUBLE PRECISION DEFAULT NULL,
  update_time TIMESTAMP DEFAULT NULL,
  CONSTRAINT pk_job_registry PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_user;
CREATE TABLE job_user (
  id SERIAL NOT NULL,
  username VARCHAR(50) NOT NULL,
  password VARCHAR(100) NOT NULL,
  role VARCHAR(50) DEFAULT NULL,
  permission VARCHAR(255) DEFAULT NULL,
  CONSTRAINT pk_job_user PRIMARY KEY (id)
);

INSERT INTO job_user (username, password, role, permission)
VALUES ('admin', '$2a$10$2KCqRbra0Yn2TwvkZxtfLuWuUP5KyCWsljO/ci5pLD27pqR3TV1vy', 'ROLE_ADMIN', NULL);

DROP TABLE IF EXISTS job_template;
CREATE TABLE job_template (
  id SERIAL NOT NULL,
  job_group INTEGER NOT NULL,
  job_cron VARCHAR(128) NOT NULL,
  job_desc VARCHAR(255) NOT NULL,
  add_time TIMESTAMP DEFAULT NULL,
  update_time TIMESTAMP DEFAULT NULL,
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
  glue_updatetime TIMESTAMP DEFAULT NULL,
  child_jobid VARCHAR(255) DEFAULT NULL,
  trigger_last_time BIGINT NOT NULL DEFAULT 0,
  trigger_next_time BIGINT NOT NULL DEFAULT 0,
  job_json TEXT DEFAULT NULL,
  jvm_param VARCHAR(200) DEFAULT NULL,
  project_id INTEGER DEFAULT NULL,
  CONSTRAINT pk_job_template PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_permission;
CREATE TABLE job_permission (
  id SERIAL NOT NULL,
  name VARCHAR(50) NOT NULL,
  description VARCHAR(64) DEFAULT NULL,
  url VARCHAR(255) DEFAULT NULL,
  pid INTEGER DEFAULT NULL,
  CONSTRAINT pk_job_permission PRIMARY KEY (id)
);

DROP TABLE IF EXISTS job_project;
CREATE TABLE job_project (
  id SERIAL NOT NULL,
  name VARCHAR(100) DEFAULT NULL,
  description VARCHAR(200) DEFAULT NULL,
  user_id INTEGER DEFAULT NULL,
  flag BOOLEAN NOT NULL DEFAULT TRUE,
  create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT pk_job_project PRIMARY KEY (id)
);
