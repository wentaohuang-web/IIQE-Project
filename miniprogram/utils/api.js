const api = {
  LOGIN_URL: '/login/xcx', //通用-登陆
  LOGOUT_URL:'/common/logout', //通用-退出
  HOME_URL: '/common/home', //通用-首页
  COMMON_GOODS: '/common/goods', //通用-商品
  COMMON_UPLOAD:'/common/upload', //通用-上传
  COMMON_XCX_PHONE:'/common/xcx/phone', //通用-小程序手机号
  COMMON_SMS_URL:'/common/sms', //通用-短信（废弃）
  MEMBER_INDEX_URL: '/member/index', //通用-会员中心
  MEMBER_INFO_URL: '/member/info', //通用-会员信息
  MEMBER_UPDATE_URL: '/member/update', //通用-会员更新信息
  MEMBER_REGISTEE_URL: '/member/register', //通用-会员注册（更新信息）
  MEMBER_COUPON_SHARE: '/member/coupon/share_info', //通用-会员优惠券分享
  PAY_URL:'/pay/xcx', //通用-发起小程序支付
  PAY_SUCCESS_URL:'/pay/success', //通用-支付成功回调
  PAY_FAIL_URL:'/pay/fail', //通用-支付失败回调
  PAY_CANCEL_URL:'/pay/cancel', //通用-支付取消回调
  PAY_RECHARGE_LOG_URL:'/pay/log/recharge', //通用-支付记录
  PAY_RECHARGE_SUM_URL:'/pay/log/recharge/sum', //通用-支付总额
  COUPON_MEMBER_LIST:'/pay/coupons',//通用-优惠券列表
  COUPON_CHECK:'/pay/check_coupon',//通用-优惠券检查
  QUESTION_LIST:'/common/question/list',//通用-反馈列表
  QUESTION_CREATE:'/common/question/create',//通用-提交反馈
  INVITE_INFO:'/invite/info',//通用-拉新信息
  INVITE_RECEIVE: '/invite/receive',//通用-领取拉新奖励
  
  //刷题相关接口
  EXAM_CMMMON_HOME: '/exam/common/home',
  STUDY_DASHBOARD: '/exam/study/dashboard',
  LEARN_SETEXAMDATE: '/exam/learning/setExamDate',
  EXAM_RESET:'/exam/reset',
  EXAM_COMMON_CHAPTERS:'/exam/common/subject/chapters',
  EXAM_COMMON_SUBJECT:'/exam/common/subject/info',
  EXAM_COMMON_QUESTION:'/exam/common/question/batch',
  EXAM_QUESTIONS_BATCH:'/exam/questions/batch',
  EXAM_QUESTIONS_REPORT:'/exam/questions/report',
  EXAM_QUESTIONS_LIST:'/exam/questions/list',
  EXAM_STUDY_SUBMIT:'/exam/study/submit',
  EXAM_STUDY_UNDO:'/exam/study/undo',
  EXAM_STUDY_SUBMIT_BATCH:'/exam/study/submitBatch',
  EXAM_FAVORITES_TOGGLE:'/exam/favorites/toggle',
  EXAM_FAVORITES_LIST:'/exam/favorites/list',
  EXAM_REPORT_DIAGNOSTIC:'/exam/report/diagnostic',
  EXAM_MISTAKES_LIST:'/exam/mistakes/list',
  EXAM_SUBMIT:'/exam/submit',
  EXAM_PAPER:'/exam/paper',
  EXAM_HISTORY:'/exam/history'
};
module.exports = api;