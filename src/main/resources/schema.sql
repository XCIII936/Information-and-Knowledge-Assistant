-- 创建数据库
CREATE DATABASE IF NOT EXISTS ika_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE ika_db;

-- 用户表
CREATE TABLE IF NOT EXISTS `user` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `username` varchar(50) NOT NULL UNIQUE,
  `password` varchar(255) NOT NULL,
  `role` varchar(20) NOT NULL DEFAULT 'student',
  `email` varchar(100),
  `phone` varchar(20),
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `status` int(11) DEFAULT 1,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文档表
CREATE TABLE IF NOT EXISTS `document` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(200) NOT NULL,
  `content` text,
  `type` varchar(20) NOT NULL,
  `path` varchar(500),
  `vector_id` varchar(100),
  `user_id` bigint(20),
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `status` int(11) DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 插入默认管理员用户（密码为admin123）
INSERT IGNORE INTO `user` (`username`, `password`, `role`, `email`, `status`) VALUES
('admin', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', 'admin', 'admin@campus.com', 1);

-- 文档元数据表
CREATE TABLE IF NOT EXISTS `document_metadata` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `document_id` bigint(20) NOT NULL,
  `doc_type` varchar(50),
  `subject` varchar(100),
  `title` varchar(200),
  `record_count` int(11) DEFAULT 0,
  `keywords` text,
  `summary` text,
  `extra_info` json,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_document_id` (`document_id`),
  KEY `idx_doc_type` (`doc_type`),
  KEY `idx_subject` (`subject`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 检索评估测试用例表
CREATE TABLE IF NOT EXISTS `evaluation_test_case` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `query` varchar(500) NOT NULL,
  `expected_doc_ids` varchar(500) NOT NULL,
  `description` varchar(200),
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 检索评估结果表
CREATE TABLE IF NOT EXISTS `evaluation_result` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `test_case_id` bigint(20) NOT NULL,
  `query` varchar(500) NOT NULL,
  `expected_doc_ids` varchar(500) NOT NULL,
  `retrieved_doc_ids` varchar(500),
  `hit` tinyint(1) DEFAULT 0,
  `reciprocal_rank` decimal(10,4) DEFAULT 0,
  `precision_at_k` decimal(10,4) DEFAULT 0,
  `top_k` int(11) DEFAULT 3,
  `evaluate_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_test_case_id` (`test_case_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;