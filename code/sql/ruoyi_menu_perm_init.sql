delete from sys_menu where perms like 'iiqe:%';

insert into sys_menu(menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
values ('IIQE后台', 0, 90, 'iiqe', null, 1, 0, 'M', '0', '0', '', 'dashboard', 'admin', now(), 'IIQE千题刷后台');

set @iiqe_root := (select menu_id from sys_menu where menu_name='IIQE后台' order by menu_id desc limit 1);

insert into sys_menu(menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
values
('仪表盘', @iiqe_root, 1, 'dashboard', 'iiqe/dashboard/index', 1, 0, 'C', '0', '0', 'iiqe:dashboard:view', 'monitor', 'admin', now(), ''),
('题库管理', @iiqe_root, 2, 'question', 'iiqe/question/index', 1, 0, 'C', '0', '0', 'iiqe:question:list', 'education', 'admin', now(), ''),
('科目章节', @iiqe_root, 3, 'course', 'iiqe/course/index', 1, 0, 'C', '0', '0', 'iiqe:course:list', 'tree-table', 'admin', now(), ''),
('用户管理', @iiqe_root, 4, 'user', 'iiqe/user/index', 1, 0, 'C', '0', '0', 'iiqe:user:list', 'user', 'admin', now(), ''),
('活动推广', @iiqe_root, 5, 'activity', 'iiqe/activity/index', 1, 0, 'C', '0', '0', 'iiqe:activity:list', 'peoples', 'admin', now(), '');

set @menu_dashboard := (select menu_id from sys_menu where parent_id=@iiqe_root and menu_name='仪表盘' limit 1);
set @menu_question := (select menu_id from sys_menu where parent_id=@iiqe_root and menu_name='题库管理' limit 1);
set @menu_course := (select menu_id from sys_menu where parent_id=@iiqe_root and menu_name='科目章节' limit 1);
set @menu_user := (select menu_id from sys_menu where parent_id=@iiqe_root and menu_name='用户管理' limit 1);
set @menu_activity := (select menu_id from sys_menu where parent_id=@iiqe_root and menu_name='活动推广' limit 1);

insert into sys_menu(menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
values
('查看总览', @menu_dashboard, 1, '#', '', 1, 0, 'F', '0', '0', 'iiqe:dashboard:overview', '#', 'admin', now(), ''),
('查看热度', @menu_dashboard, 2, '#', '', 1, 0, 'F', '0', '0', 'iiqe:dashboard:subjectHeat', '#', 'admin', now(), ''),
('查看告警', @menu_dashboard, 3, '#', '', 1, 0, 'F', '0', '0', 'iiqe:dashboard:alerts', '#', 'admin', now(), ''),

('题目查询', @menu_question, 1, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:list', '#', 'admin', now(), ''),
('题目新增', @menu_question, 2, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:add', '#', 'admin', now(), ''),
('题目修改', @menu_question, 3, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:edit', '#', 'admin', now(), ''),
('题目删除', @menu_question, 4, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:remove', '#', 'admin', now(), ''),
('题库导入', @menu_question, 5, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:import', '#', 'admin', now(), ''),
('题库导出', @menu_question, 6, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:export', '#', 'admin', now(), ''),
('重算难度', @menu_question, 7, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:recalculate', '#', 'admin', now(), ''),
('导入模板下载', @menu_question, 8, '#', '', 1, 0, 'F', '0', '0', 'iiqe:question:template', '#', 'admin', now(), ''),

('课程查询', @menu_course, 1, '#', '', 1, 0, 'F', '0', '0', 'iiqe:course:list', '#', 'admin', now(), ''),
('课程新增', @menu_course, 2, '#', '', 1, 0, 'F', '0', '0', 'iiqe:course:add', '#', 'admin', now(), ''),
('课程修改', @menu_course, 3, '#', '', 1, 0, 'F', '0', '0', 'iiqe:course:edit', '#', 'admin', now(), ''),
('课程删除', @menu_course, 4, '#', '', 1, 0, 'F', '0', '0', 'iiqe:course:remove', '#', 'admin', now(), ''),
('科目查询', @menu_course, 5, '#', '', 1, 0, 'F', '0', '0', 'iiqe:subject:list', '#', 'admin', now(), ''),
('科目新增', @menu_course, 6, '#', '', 1, 0, 'F', '0', '0', 'iiqe:subject:add', '#', 'admin', now(), ''),
('科目修改', @menu_course, 7, '#', '', 1, 0, 'F', '0', '0', 'iiqe:subject:edit', '#', 'admin', now(), ''),
('科目删除', @menu_course, 8, '#', '', 1, 0, 'F', '0', '0', 'iiqe:subject:remove', '#', 'admin', now(), ''),
('章节查询', @menu_course, 9, '#', '', 1, 0, 'F', '0', '0', 'iiqe:chapter:list', '#', 'admin', now(), ''),
('章节新增', @menu_course, 10, '#', '', 1, 0, 'F', '0', '0', 'iiqe:chapter:add', '#', 'admin', now(), ''),
('章节修改', @menu_course, 11, '#', '', 1, 0, 'F', '0', '0', 'iiqe:chapter:edit', '#', 'admin', now(), ''),
('章节删除', @menu_course, 12, '#', '', 1, 0, 'F', '0', '0', 'iiqe:chapter:remove', '#', 'admin', now(), ''),

('用户注册查询', @menu_user, 1, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:register:list', '#', 'admin', now(), ''),
('用户注册导出', @menu_user, 2, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:register:export', '#', 'admin', now(), ''),
('用户续期', @menu_user, 3, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:renew', '#', 'admin', now(), ''),
('用户删除', @menu_user, 4, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:remove', '#', 'admin', now(), ''),
('学习列表查询', @menu_user, 5, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:learning:list', '#', 'admin', now(), ''),
('学习导出', @menu_user, 6, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:learning:export', '#', 'admin', now(), ''),
('学习重置', @menu_user, 7, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:learning:reset', '#', 'admin', now(), ''),
('薄弱点导出', @menu_user, 8, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:weak:export', '#', 'admin', now(), ''),
('学习报告查看', @menu_user, 9, '#', '', 1, 0, 'F', '0', '0', 'iiqe:user:learning:report', '#', 'admin', now(), ''),

('活动查询', @menu_activity, 1, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:list', '#', 'admin', now(), ''),
('活动新增', @menu_activity, 2, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:add', '#', 'admin', now(), ''),
('活动修改', @menu_activity, 3, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:edit', '#', 'admin', now(), ''),
('活动统计', @menu_activity, 4, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:stats', '#', 'admin', now(), ''),
('活动日志查询', @menu_activity, 5, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:logs', '#', 'admin', now(), ''),
('活动日志导出', @menu_activity, 6, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:logs:export', '#', 'admin', now(), ''),
('活动发券', @menu_activity, 7, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:coupon:distribute', '#', 'admin', now(), ''),
('推广员查询', @menu_activity, 8, '#', '', 1, 0, 'F', '0', '0', 'iiqe:activity:promoter:list', '#', 'admin', now(), ''),
('文件上传', @menu_course, 13, '#', '', 1, 0, 'F', '0', '0', 'iiqe:file:upload', '#', 'admin', now(), '');

set @admin_role_id := (select role_id from sys_role where role_key='admin' limit 1);
insert ignore into sys_role_menu(role_id, menu_id)
select @admin_role_id, menu_id from sys_menu where parent_id=@iiqe_root or menu_id=@iiqe_root;
