-- ========================================
-- IIQE 千题刷后台管理系统 DDL (H2 MODE=MySQL)
-- 对齐 design.md §5 数据库结构规范
-- ========================================

-- 大类课程
create table if not exists sys_course (
  id bigint auto_increment primary key,
  name varchar(128) not null,
  code varchar(32) not null,
  status int not null default 1 comment '1:上架 0:下架',
  remark varchar(500),
  create_by varchar(64),
  create_time timestamp default current_timestamp,
  update_by varchar(64),
  update_time timestamp
);

-- 具体科目
create table if not exists sys_subject (
  id bigint auto_increment primary key,
  course_id bigint not null,
  code varchar(32) not null,
  name varchar(128) not null,
  short_name varchar(64) comment '科目简称',
  cover_url varchar(255),
  tags varchar(255),
  total_questions int default 0,
  mock_total_questions int default 100 comment '全真模考总题量',
  mock_duration_minutes int default 120 comment '全真模考限时(分)',
  description text,
  status int not null default 1,
  create_time timestamp default current_timestamp,
  update_time timestamp
);

-- 章节
create table if not exists sys_chapter (
  id bigint auto_increment primary key,
  course_id bigint not null,
  subject_id bigint not null,
  name varchar(128) not null,
  question_count int default 0,
  exam_planned_count int default 0,
  weight decimal(5,2) default 0 comment '考纲权重占比(%)',
  sort_order int default 0
);
create index if not exists idx_chapter_subject on sys_chapter(subject_id);

-- 题库 (对齐 design.md: options/reference/min_duration_ms/difficulty_version)
create table if not exists sys_question (
  id bigint auto_increment primary key,
  course_id bigint not null,
  subject_id bigint not null,
  chapter_id bigint not null,
  content clob not null,
  options clob not null comment '选项 JSON Array [{label,content}]',
  answer varchar(64) not null,
  analysis clob,
  reference clob comment '参考章节',
  difficulty int default 1 comment '0:简单 1:普通 2:困难 3:地狱',
  min_duration_ms int default 1500 comment '基于字数的物理阅读下限(毫秒)',
  stats_attempts int default 0,
  stats_errors int default 0,
  status int default 1 comment '1:正常/上架 2:用户报错/下架审核中',
  is_must_do int default 0 comment '是否必做/押题',
  difficulty_version varchar(16) default 'v1' comment '难度算法口径版本',
  create_by varchar(64),
  create_time timestamp default current_timestamp,
  update_by varchar(64),
  update_time timestamp
);
create index if not exists idx_question_subject_chapter on sys_question(subject_id, chapter_id);
-- B-P1-10: 补充缺失索引
create index if not exists idx_question_subject_status on sys_question(subject_id, status);
create index if not exists idx_question_subject_mustdo on sys_question(subject_id, is_must_do);
create index if not exists idx_question_subject_chapter_diff on sys_question(subject_id, chapter_id, difficulty);

-- C端用户 (对齐 design.md: avatar/contact_phone/email/is_promoter/promoter_status/avg_speed_ms)
create table if not exists sys_user (
  id bigint auto_increment primary key,
  nickname varchar(64),
  openid varchar(64),
  avatar varchar(255) comment '头像URL',
  phone varchar(32),
  contact_phone varchar(32) comment '常用联系手机',
  email varchar(128),
  member_type varchar(32) default 'trial' comment 'trial/vip',
  member_expire_at varchar(32),
  is_promoter int default 0 comment '是否推广员',
  promoter_status varchar(32) default 'normal' comment 'normal/revoked',
  trial_count int default 0,
  daily_limit int default 200,
  avg_speed_ms float default 15000 comment 'EMA 指数平滑动态手速(ms)',
  created_at timestamp default current_timestamp
);

-- 用户学习概况
create table if not exists sys_user_learning (
  id bigint auto_increment primary key,
  user_id bigint not null,
  subject_id bigint not null,
  exam_date varchar(32),
  progress_rate decimal(5,2) default 0,
  predicted_score decimal(5,2) default 0,
  predicted_status varchar(16),
  best_mock_score decimal(5,2) default 0
);
create index if not exists idx_learning_user on sys_user_learning(user_id);
create unique index if not exists uk_learning_user_subject on sys_user_learning(user_id, subject_id);

-- 用户做题记录 (design.md §5 user_records — 含间隔重复算法核心字段)
create table if not exists sys_user_record (
  id bigint auto_increment primary key,
  user_id bigint not null,
  question_id bigint not null,
  subject_id bigint not null,
  chapter_id bigint default 0 comment '章节ID',
  course_id bigint default 0 comment '科目ID (冗余)',
  user_answer varchar(64),
  is_correct int default 0,
  duration_ms bigint default 0,
  mode varchar(16) default 'practice' comment 'practice/mock',
  interval_days double default 0 comment '复习间隔(天)',
  next_review bigint default 0 comment '下次复习时间戳(ms)',
  lapses int default 0 comment '累计答错次数',
  is_mastered int default 0 comment '是否已掌握(秒懂)',
  learning_step int default 0 comment '0:正常, 1:纠错队列',
  schedule_version varchar(16) default 'v1' comment '复习调度口径版本',
  is_archived int default 0 comment 'P1-5: 0=正常, 1=已归档(考试重置/二战时逻辑删除)',
  create_time timestamp default current_timestamp,
  update_time timestamp
);
create index if not exists idx_record_user_question on sys_user_record(user_id, question_id);
create index if not exists idx_record_next_review on sys_user_record(user_id, next_review);
create index if not exists idx_record_user_subject_archived on sys_user_record(user_id, subject_id, is_archived);
create unique index if not exists uk_record_user_subject_question on sys_user_record(user_id, subject_id, question_id, is_archived);

-- 模考记录 (design.md §5 exam_records — 含试卷快照与口径版本)
create table if not exists sys_exam_record (
  id bigint auto_increment primary key,
  user_id bigint not null,
  subject_id bigint not null,
  course_id bigint default 0,
  paper_id varchar(64) comment 'P1-3: 试卷唯一标识(前端UUID, 幂等去重)',
  score decimal(5,2),
  total_questions int,
  correct_count int,
  duration_seconds int,
  question_details clob comment '试卷详情JSON(题号、对错、用户答案)',
  prediction_version varchar(16) default 'v1' comment '预测分口径版本',
  create_time timestamp default current_timestamp
);
create index if not exists idx_exam_user on sys_exam_record(user_id, subject_id);
create unique index if not exists uk_exam_paper_id on sys_exam_record(paper_id);

-- 题目报错记录 (design.md §5 question_reports)
create table if not exists sys_question_report (
  id bigint auto_increment primary key,
  question_id bigint not null,
  user_id bigint not null,
  type varchar(32) default 'error' comment 'error/unclear/duplicate/other',
  content varchar(500),
  status varchar(16) default 'pending' comment 'pending/resolved/rejected',
  resolve_remark varchar(500),
  create_time timestamp default current_timestamp,
  resolve_time timestamp
);
create index if not exists idx_report_question on sys_question_report(question_id);
create index if not exists idx_report_status on sys_question_report(status);

-- 用户收藏 (design.md §5 user_favorites)
create table if not exists sys_user_favorite (
  id bigint auto_increment primary key,
  user_id bigint not null,
  question_id bigint not null,
  create_time timestamp default current_timestamp
);
create unique index if not exists idx_user_fav on sys_user_favorite(user_id, question_id);

-- 充值商品
create table if not exists sys_goods (
  id bigint auto_increment primary key,
  goods_name varchar(128) not null,
  goods_price decimal(10,2) not null,
  underline_price decimal(10,2) default 0,
  remark varchar(255),
  tag varchar(64),
  days int default 30,
  status int default 1,
  create_time timestamp default current_timestamp
);

-- 充值订单/记录
create table if not exists sys_recharge_order (
  id bigint auto_increment primary key,
  user_id bigint not null,
  goods_id bigint not null,
  goods_name varchar(128) not null,
  pay_money decimal(10,2) not null,
  discount_amount decimal(10,2) default 0,
  coupon_code varchar(64),
  user_coupon_id varchar(64),
  pay_result varchar(16) default '00' comment '00:待支付 10:成功 20:失败',
  create_time timestamp default current_timestamp,
  update_time timestamp
);
create index if not exists idx_recharge_user on sys_recharge_order(user_id, create_time);

-- 活动
create table if not exists sys_activity (
  id bigint auto_increment primary key,
  name varchar(128) not null,
  type varchar(32) not null,
  status varchar(32) not null,
  participants int default 0,
  start_time varchar(32),
  end_time varchar(32),
  config_text clob,
  create_time timestamp default current_timestamp
);

-- 活动日志
create table if not exists sys_activity_log (
  id bigint auto_increment primary key,
  activity_id bigint not null,
  event_time varchar(32),
  promoter varchar(64),
  target_user varchar(64),
  event_name varchar(64),
  status varchar(32),
  reward varchar(64)
);
