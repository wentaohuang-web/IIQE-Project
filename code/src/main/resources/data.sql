-- ========================================
-- 种子数据 (对齐重构后的 schema.sql)
-- ========================================

insert into sys_course(name, code, status) values ('保险基础', 'P1', 1);
insert into sys_course(name, code, status) values ('保险实务', 'P3', 1);

insert into sys_subject(course_id, code, name, short_name, cover_url, tags, total_questions, mock_total_questions, mock_duration_minutes, status)
values (1, 'P1-A', '保险基础上卷', '卷一', '', '基础,高频', 3000, 100, 120, 1);
insert into sys_subject(course_id, code, name, short_name, cover_url, tags, total_questions, mock_total_questions, mock_duration_minutes, status)
values (1, 'P1-B', '保险基础下卷', '卷二', '', '进阶', 2000, 80, 90, 1);

insert into sys_chapter(course_id, subject_id, name, question_count, exam_planned_count, weight, sort_order)
values (1, 1, '风险管理', 300, 30, 15.0, 1);
insert into sys_chapter(course_id, subject_id, name, question_count, exam_planned_count, weight, sort_order)
values (1, 1, '保险合同', 500, 50, 35.0, 2);
insert into sys_chapter(course_id, subject_id, name, question_count, exam_planned_count, weight, sort_order)
values (1, 1, '保险原理', 400, 40, 25.0, 3);
insert into sys_chapter(course_id, subject_id, name, question_count, exam_planned_count, weight, sort_order)
values (1, 1, '保险法规', 300, 30, 25.0, 4);

-- 题库种子数据 (多题)
insert into sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version)
values (1, 1, 1, '下列哪项属于可保风险特征？', '[{"label":"A","content":"必然发生"},{"label":"B","content":"纯粹风险"},{"label":"C","content":"投机风险"},{"label":"D","content":"不可测量"}]', 'B', '纯粹风险可保', '第一章', 1, 1500, 80, 24, 1, 1, 'v1');

insert into sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version)
values (1, 1, 1, '风险管理的首要步骤是什么？', '[{"label":"A","content":"风险评估"},{"label":"B","content":"风险识别"},{"label":"C","content":"风险控制"},{"label":"D","content":"风险转移"}]', 'B', '风险识别是风险管理的第一步', '第一章', 0, 1500, 120, 12, 1, 0, 'v1');

insert into sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version)
values (1, 1, 2, '保险合同的基本条款不包括以下哪项？', '[{"label":"A","content":"保险标的"},{"label":"B","content":"保险金额"},{"label":"C","content":"投资收益率"},{"label":"D","content":"保险费"}]', 'C', '投资收益率不是保险合同基本条款', '第二章', 1, 1800, 95, 38, 1, 0, 'v1');

insert into sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version)
values (1, 1, 2, '最大诚信原则要求投保人如实告知的信息范围是？', '[{"label":"A","content":"所有个人信息"},{"label":"B","content":"重要事实"},{"label":"C","content":"保险公司询问的内容"},{"label":"D","content":"仅既往病史"}]', 'B', '最大诚信原则要求披露重要事实', '第二章', 2, 2200, 50, 35, 1, 0, 'v1');

insert into sys_question(course_id, subject_id, chapter_id, content, options, answer, analysis, reference, difficulty, min_duration_ms, stats_attempts, stats_errors, status, is_must_do, difficulty_version)
values (1, 1, 3, '保险利益原则的核心目的是什么？', '[{"label":"A","content":"防止道德风险"},{"label":"B","content":"提高保费收入"},{"label":"C","content":"简化理赔流程"},{"label":"D","content":"扩大保险覆盖面"}]', 'A', '保险利益原则旨在防止道德风险和赌博行为', '第三章', 1, 1800, 70, 21, 1, 0, 'v1');

-- C端用户
insert into sys_user(nickname, openid, avatar, phone, contact_phone, email, member_type, member_expire_at, is_promoter, promoter_status, trial_count, daily_limit, avg_speed_ms)
values ('张三', 'wx_openid_001', '', '13800000001', '', '', 'VIP', '2026-12-31', 0, 'normal', 20, 300, 15000);
insert into sys_user(nickname, openid, avatar, phone, contact_phone, email, member_type, member_expire_at, is_promoter, promoter_status, trial_count, daily_limit, avg_speed_ms)
values ('李四', 'wx_openid_002', '', '13800000002', '', '', 'trial', '', 0, 'normal', 5, 200, 12000);

-- 充值商品
insert into sys_goods(goods_name, goods_price, underline_price, remark, tag, days, status)
values ('包月会员', 299.00, 399.00, '无限刷题 + 会员权益', '热销', 30, 1);
insert into sys_goods(goods_name, goods_price, underline_price, remark, tag, days, status)
values ('季度会员', 699.00, 999.00, '适合系统冲刺备考', '推荐', 90, 1);
insert into sys_goods(goods_name, goods_price, underline_price, remark, tag, days, status)
values ('年度会员', 1999.00, 2999.00, '全程备考畅学', '超值', 365, 1);

-- 充值记录
insert into sys_recharge_order(user_id, goods_id, goods_name, pay_money, discount_amount, coupon_code, user_coupon_id, pay_result, create_time)
values (1, 1, '包月会员', 299.00, 0, null, null, '10', CURRENT_TIMESTAMP);

insert into sys_user_learning(user_id, subject_id, exam_date, progress_rate, predicted_score, predicted_status, best_mock_score)
values (1, 1, '2026-06-01', 42.5, 71.2, 'pass', 68.0);
insert into sys_user_learning(user_id, subject_id, exam_date, progress_rate, predicted_score, predicted_status, best_mock_score)
values (2, 1, '2026-07-01', 15.0, 45.0, 'risk', 0);

-- 用户做题记录 (含间隔重复算法字段)
insert into sys_user_record(user_id, question_id, subject_id, chapter_id, course_id, user_answer, is_correct, duration_ms, mode, interval_days, next_review, lapses, is_mastered, learning_step, schedule_version)
values (1, 1, 1, 1, 1, 'B', 1, 12000, 'practice', 2.0, 0, 0, 0, 0, 'v1');
insert into sys_user_record(user_id, question_id, subject_id, chapter_id, course_id, user_answer, is_correct, duration_ms, mode, interval_days, next_review, lapses, is_mastered, learning_step, schedule_version)
values (1, 3, 1, 2, 1, 'A', 0, 8000, 'practice', 0.0007, 0, 2, 0, 1, 'v1');

-- 活动
insert into sys_activity(name, type, status, participants, start_time, end_time, config_text)
values ('春节拉新', 'invite', 'running', 1200, '2026-01-20', '2026-02-20', '{"reward":"coupon"}');

insert into sys_activity_log(activity_id, event_time, promoter, target_user, event_name, status, reward)
values (1, '2026-01-21 09:20:00', '推广员A', '用户001', 'invite_success', 'success', '7天会员');
