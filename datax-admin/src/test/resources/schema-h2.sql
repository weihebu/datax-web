CREATE TABLE IF NOT EXISTS `job_group` (
  `id` int NOT NULL AUTO_INCREMENT,
  `app_name` varchar(64) NOT NULL,
  `title` varchar(32) NOT NULL,
  `order` int NOT NULL DEFAULT 0,
  `address_type` tinyint NOT NULL DEFAULT 0,
  `address_list` varchar(512) DEFAULT NULL,
  PRIMARY KEY (`id`)
);

MERGE INTO `job_group` (`id`, `app_name`, `title`, `order`, `address_type`, `address_list`) KEY (`id`)
VALUES (1, 'datax-executor', 'datax执行器', 1, 0, NULL);

CREATE TABLE IF NOT EXISTS `job_info` (
  `id` int NOT NULL AUTO_INCREMENT,
  `job_group` int NOT NULL,
  `job_cron` varchar(128) NOT NULL,
  `job_desc` varchar(255) NOT NULL,
  `project_id` int DEFAULT NULL,
  `add_time` timestamp DEFAULT NULL,
  `update_time` timestamp DEFAULT NULL,
  `user_id` int NOT NULL,
  `alarm_email` varchar(255) DEFAULT NULL,
  `executor_route_strategy` varchar(50) DEFAULT NULL,
  `executor_handler` varchar(255) DEFAULT NULL,
  `executor_param` varchar(512) DEFAULT NULL,
  `executor_block_strategy` varchar(50) DEFAULT NULL,
  `executor_timeout` int NOT NULL DEFAULT 0,
  `executor_fail_retry_count` int NOT NULL DEFAULT 0,
  `glue_type` varchar(50) NOT NULL,
  `glue_source` clob DEFAULT NULL,
  `glue_remark` varchar(128) DEFAULT NULL,
  `glue_updatetime` timestamp DEFAULT NULL,
  `child_jobid` varchar(255) DEFAULT NULL,
  `trigger_status` tinyint NOT NULL DEFAULT 0,
  `trigger_last_time` bigint NOT NULL DEFAULT 0,
  `trigger_next_time` bigint NOT NULL DEFAULT 0,
  `job_json` clob DEFAULT NULL,
  `replace_param` varchar(100) DEFAULT NULL,
  `jvm_param` varchar(200) DEFAULT NULL,
  `inc_start_time` timestamp DEFAULT NULL,
  `partition_info` varchar(100) DEFAULT NULL,
  `last_handle_code` int DEFAULT 0,
  `replace_param_type` varchar(255) DEFAULT NULL,
  `reader_table` varchar(255) DEFAULT NULL,
  `primary_key` varchar(50) DEFAULT NULL,
  `inc_start_id` varchar(20) DEFAULT NULL,
  `increment_type` tinyint DEFAULT 0,
  `datasource_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_jdbc_datasource` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `datasource_name` varchar(200) NOT NULL,
  `datasource` varchar(45) NOT NULL,
  `datasource_group` varchar(200) DEFAULT 'Default',
  `database_name` varchar(45) DEFAULT NULL,
  `jdbc_username` varchar(100) DEFAULT NULL,
  `jdbc_password` varchar(200) DEFAULT NULL,
  `jdbc_url` varchar(500) NOT NULL,
  `jdbc_driver_class` varchar(200) DEFAULT NULL,
  `zk_adress` varchar(200) DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_by` varchar(20) DEFAULT NULL,
  `create_date` timestamp DEFAULT CURRENT_TIMESTAMP,
  `update_by` varchar(20) DEFAULT NULL,
  `update_date` timestamp DEFAULT NULL,
  `comments` varchar(1000) DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_lock` (
  `lock_name` varchar(50) NOT NULL,
  PRIMARY KEY (`lock_name`)
);

MERGE INTO `job_lock` (`lock_name`) KEY (`lock_name`) VALUES ('schedule_lock');

CREATE TABLE IF NOT EXISTS `job_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `job_group` int NOT NULL,
  `job_id` int NOT NULL,
  `job_desc` varchar(255) DEFAULT NULL,
  `executor_address` varchar(255) DEFAULT NULL,
  `executor_handler` varchar(255) DEFAULT NULL,
  `executor_param` varchar(512) DEFAULT NULL,
  `executor_sharding_param` varchar(20) DEFAULT NULL,
  `executor_fail_retry_count` int DEFAULT 0,
  `trigger_time` timestamp DEFAULT NULL,
  `trigger_code` int NOT NULL,
  `trigger_msg` clob DEFAULT NULL,
  `handle_time` timestamp DEFAULT NULL,
  `handle_code` int NOT NULL,
  `handle_msg` clob DEFAULT NULL,
  `alarm_status` tinyint NOT NULL DEFAULT 0,
  `process_id` varchar(20) DEFAULT NULL,
  `max_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_log_report` (
  `id` int NOT NULL AUTO_INCREMENT,
  `trigger_day` timestamp DEFAULT NULL,
  `running_count` int NOT NULL DEFAULT 0,
  `suc_count` int NOT NULL DEFAULT 0,
  `fail_count` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_logglue` (
  `id` int NOT NULL AUTO_INCREMENT,
  `job_id` int NOT NULL,
  `glue_type` varchar(50) DEFAULT NULL,
  `glue_source` clob DEFAULT NULL,
  `glue_remark` varchar(128) NOT NULL,
  `add_time` timestamp DEFAULT NULL,
  `update_time` timestamp DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_registry` (
  `id` int NOT NULL AUTO_INCREMENT,
  `registry_group` varchar(50) NOT NULL,
  `registry_key` varchar(191) NOT NULL,
  `registry_value` varchar(191) NOT NULL,
  `cpu_usage` double DEFAULT NULL,
  `memory_usage` double DEFAULT NULL,
  `load_average` double DEFAULT NULL,
  `update_time` timestamp DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_user` (
  `id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(50) NOT NULL,
  `password` varchar(100) NOT NULL,
  `role` varchar(50) DEFAULT NULL,
  `permission` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
);

MERGE INTO `job_user` (`id`, `username`, `password`, `role`, `permission`) KEY (`id`)
VALUES (1, 'admin', '$2a$10$2KCqRbra0Yn2TwvkZxtfLuWuUP5KyCWsljO/ci5pLD27pqR3TV1vy', 'ROLE_ADMIN', NULL);

CREATE TABLE IF NOT EXISTS `job_template` (
  `id` int NOT NULL AUTO_INCREMENT,
  `job_group` int NOT NULL,
  `job_cron` varchar(128) NOT NULL,
  `job_desc` varchar(255) NOT NULL,
  `add_time` timestamp DEFAULT NULL,
  `update_time` timestamp DEFAULT NULL,
  `user_id` int NOT NULL,
  `alarm_email` varchar(255) DEFAULT NULL,
  `executor_route_strategy` varchar(50) DEFAULT NULL,
  `executor_handler` varchar(255) DEFAULT NULL,
  `executor_param` varchar(512) DEFAULT NULL,
  `executor_block_strategy` varchar(50) DEFAULT NULL,
  `executor_timeout` int NOT NULL DEFAULT 0,
  `executor_fail_retry_count` int NOT NULL DEFAULT 0,
  `glue_type` varchar(50) NOT NULL,
  `glue_source` clob DEFAULT NULL,
  `glue_remark` varchar(128) DEFAULT NULL,
  `glue_updatetime` timestamp DEFAULT NULL,
  `child_jobid` varchar(255) DEFAULT NULL,
  `trigger_last_time` bigint NOT NULL DEFAULT 0,
  `trigger_next_time` bigint NOT NULL DEFAULT 0,
  `job_json` clob DEFAULT NULL,
  `jvm_param` varchar(200) DEFAULT NULL,
  `project_id` int DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_permission` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  `description` varchar(64) DEFAULT NULL,
  `url` varchar(255) DEFAULT NULL,
  `pid` int DEFAULT NULL,
  PRIMARY KEY (`id`)
);

CREATE TABLE IF NOT EXISTS `job_project` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) DEFAULT NULL,
  `description` varchar(200) DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `flag` tinyint DEFAULT 1,
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP,
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
);
