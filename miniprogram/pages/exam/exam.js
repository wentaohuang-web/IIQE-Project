const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const questionUtils = require('../../utils/questionUtils.js');
const { get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关，禁止各页面独立声明
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

// P0-1: 获取当前科目ID的统一入口
function getCourseId() {
  return app.globalData.currentCourseId || wx.getStorageSync('currentCourseId') || '';
}
function getSubjectCode() {
  return app.globalData.currentSubjectCode || wx.getStorageSync('currentSubjectCode') || '';
}

const CONSTANTS = {
  MOCK_PAPER_LIMIT: 50, // 测试环境提取题量
  DEFAULT_DURATION: 7200, // 默认 120 分钟
  DEFAULT_PASS_SCORE: 70, // 默认及格分数
  DEFAULT_DAILY_EXAM_LIMIT: 20 // 默认每天模考限额
};

function normalizeDailyLimit(value, fallback) {
  if (value === undefined || value === null || value === '') {
    return fallback;
  }

  const parsedValue = Number(value);
  return Number.isNaN(parsedValue) ? fallback : parsedValue;
}

function isDevelopmentMode() {
  return !app.globalData.isProduction;
}

function logExamLimitDebug(message, payload) {
  if (isDevelopmentMode()) {
    console.log(message, payload);
  }
}

function warnExamLimitDebug(message, payload) {
  if (isDevelopmentMode()) {
    console.warn(message, payload);
  }
}

Page({
  data: {
    isReviewMode: false,
    questions: [],
    currentIndex: 0,
    totalCount: 0,
    
    // Swiper 控制
    swiperDuration: 300,
    
    // 答题卡状态
    questionGrid: [],
    showGrid: false,
    
    // 倒计时 (定时器挂载在 this.timer 上以符合最佳实践，不放进 data)
    timeLeft: CONSTANTS.DEFAULT_DURATION,
    totalDuration: CONSTANTS.DEFAULT_DURATION,
    timeDisplay: '120:00',
    
    // 考试状态
    isSubmitted: false,
    score: 0,
    correctCount: 0,
    passScore: 70, // 动态记录该套题的及格线，兜底70分

    // 权限与弹窗控制
    isUpgradeModalShow: false
  },

  onLoad() {
    // 1. 登录与身份校验：模考属于高阶功能，严禁游客直接访问
    if (!app.globalData.isLogin) {
      wx.showToast({
        title: '请先登录',
        icon: 'none',
        duration: 2000
      });
      setTimeout(() => { wx.navigateBack(); }, 2000);
      return;
    }

    this.timer = null; // 挂载定时器实例
    this._upgradePending = false; // 标记是否刚从“立即升级”流程跳转出去
    this.retrySubmitUnfinishedExam(); // 尝试上传之前失败的成绩

    // C-P1-5: 尝试恢复中断的模考进度
    const progressKey = this._getProgressCacheKey();
    try {
      const saved = wx.getStorageSync(progressKey);
      if (saved && saved.questions && saved.questions.length > 0) {
        wx.showModal({
          title: '发现未完成的考试',
          content: `上次答到第 ${(saved.currentIndex || 0) + 1} 题，是否继续？`,
          confirmText: '继续考试',
          cancelText: '重新开始',
          success: (res) => {
            if (res.confirm) {
              this.restoreExamProgress(saved);
            } else {
              wx.removeStorageSync(progressKey);
              this.initExam();
            }
          }
        });
        return;
      }
    } catch (e) { /* no saved progress */ }

    this.initExam();
  },

  // C-P1-5: 恢复模考进度
  restoreExamProgress(saved) {
    this.setData({
      questions: saved.questions,
      totalCount: saved.questions.length,
      currentIndex: saved.currentIndex || 0,
      questionGrid: saved.questionGrid || saved.questions.map(() => ({ answered: false, selectedPrefix: null })),
      timeLeft: saved.timeLeft || CONSTANTS.DEFAULT_DURATION,
      totalDuration: saved.totalDuration || CONSTANTS.DEFAULT_DURATION,
      timeDisplay: this.formatTime(saved.timeLeft || CONSTANTS.DEFAULT_DURATION),
      passScore: saved.passScore || CONSTANTS.DEFAULT_PASS_SCORE
    });
    this.questionStartTime = Date.now();
    this.startTimer();
  },

  // C-P1-5: 生成模考进度缓存 Key
  _getProgressCacheKey() {
    const userInfo = wx.getStorageSync('userInfo') || {};
    const uid = userInfo.id || 'guest';
    return `exam_progress_${uid}`;
  },

  // C-P1-5: 保存模考进度 (定时器每 10 秒触发一次)
  _saveExamProgress() {
    if (this.data.isSubmitted) return;
    try {
      wx.setStorageSync(this._getProgressCacheKey(), {
        questions: this.data.questions,
        currentIndex: this.data.currentIndex,
        questionGrid: this.data.questionGrid,
        timeLeft: this.data.timeLeft,
        totalDuration: this.data.totalDuration,
        passScore: this.data.passScore,
        timestamp: Date.now()
      });
    } catch (e) {
      console.warn('[Exam] 保存进度失败:', e);
    }
  },

  onShow() {
    // 从“立即升级”返回 exam 页后的兜底分流：已升级则继续发卷；未升级则退出当前受限页
    if (this._upgradePending) {
      this._upgradePending = false;
      const userInfo = wx.getStorageSync('userInfo') || {};
      const isVip = userInfo.member_type === 'vip';

      // 仅在还未开始模考（无题目）时触发返回兜底，避免打断正常考试
      if (!isVip && this.data.questions.length === 0) {
        this.reportUpgradeCancelBackEvent();
        wx.showToast({
          title: '未完成支付，已返回',
          icon: 'none',
          duration: 1000
        });
        setTimeout(() => {
          wx.navigateBack();
        }, 1000);
        return;
      }

      if (isVip && this.data.questions.length === 0) {
        this.initExam();
        return;
      }
    }

    // 恢复定时器（未交卷、未超时、且已有试卷才恢复）
    if (!this.data.isSubmitted && this.data.timeLeft > 0 && !this.timer && this.data.questions.length > 0) {
      this.startTimer();
    }
  },

  // 埋点：从支付页返回后未升级，统一回退上一页
  reportUpgradeCancelBackEvent() {
    const eventData = {
      page: 'exam',
      action: 'payment_cancel_back',
      memberType: (wx.getStorageSync('userInfo') || {}).member_type || 'trial',
      courseId: getCourseId() || 'unknown',
      subjectCode: getSubjectCode() || 'unknown',
      timestamp: Date.now()
    };

    try {
      if (typeof wx.reportAnalytics === 'function') {
        wx.reportAnalytics('exam_payment_cancel_back', eventData);
      }
    } catch (e) {
      console.warn('[Exam] 上报支付取消回退埋点失败:', e);
    }

    console.log('[Track] exam_payment_cancel_back', eventData);
  },

  onHide() {
    // C-P1-5: 隐藏时保存进度
    this._saveExamProgress();
    this.destroyTimer();
  },

  onUnload() {
    // C-P1-5: 卸载前保存进度
    this._saveExamProgress();
    this.destroyTimer();
  },

  destroyTimer() {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = null;
    }
  },

  // 生成防止串车的答卷缓存唯一 Key
  getUnsubmittedCacheKey() {
    const userInfo = wx.getStorageSync('userInfo') || {};
    const uid = userInfo.id || 'guest';
    return `unsubmitted_exam_${uid}`;
  },

  // === 非会员每日模考限额拦截拦截 (白皮书协同) ===
  async checkExamLimit() {
    const userInfo = wx.getStorageSync('userInfo') || {};
    const memberType = userInfo.member_type || 'trial';

    if (memberType === 'vip') {
      logExamLimitDebug('[ExamLimit] 会员放行', {
        memberType,
        userDailyLimit: userInfo.daily_exam_limit
      });
      return true;
    }

    let dailyLimit = CONSTANTS.DEFAULT_DAILY_EXAM_LIMIT;
    let systemDailyLimit;
    try {
      const config = await dataLoader.loadConfig('system');
      systemDailyLimit = normalizeDailyLimit(
        config?.common?.globalRules?.dailyExamLimit,
        undefined
      );
      if (systemDailyLimit !== undefined) {
        dailyLimit = systemDailyLimit;
      }
    } catch (e) {
      warnExamLimitDebug('[ExamLimit] 加载系统配置失败，使用默认值', e);
    }

    const userDailyLimit = userInfo.daily_exam_limit;
    const limitSource = userDailyLimit !== undefined && userDailyLimit !== null
      ? 'userInfo.daily_exam_limit'
      : systemDailyLimit !== undefined
        ? 'system.common.globalRules.dailyExamLimit'
        : 'CONSTANTS.DEFAULT_DAILY_EXAM_LIMIT';

    dailyLimit = normalizeDailyLimit(userDailyLimit, dailyLimit);

    const today = new Date().toLocaleDateString('en-CA');
    const limitKey = `exam_num_${today}`;
    const todayCount = wx.getStorageSync(limitKey) || 0;

    logExamLimitDebug('[ExamLimit] 诊断信息', {
      memberType,
      limitSource,
      userDailyLimit,
      systemDailyLimit,
      finalDailyLimit: dailyLimit,
      finalDailyLimitType: typeof dailyLimit,
      todayCount,
      todayCountType: typeof todayCount,
      limitKey
    });

    if (dailyLimit === -1) return true;

    if (dailyLimit === 0 || todayCount >= dailyLimit) {
      warnExamLimitDebug('[ExamLimit] 命中拦截', {
        reason: dailyLimit === 0 ? 'limit_zero' : 'count_reached',
        limitSource,
        userDailyLimit,
        systemDailyLimit,
        finalDailyLimit: dailyLimit,
        todayCount
      });
      this.showUpgradeModal();
      return false;
    }
    return true;
  },

  incrementExamUsage() {
    const userInfo = wx.getStorageSync('userInfo') || {};
    if (userInfo.member_type === 'vip') return;

    const today = new Date().toLocaleDateString('en-CA');
    const limitKey = `exam_num_${today}`;
    const todayCount = wx.getStorageSync(limitKey) || 0;
    wx.setStorageSync(limitKey, todayCount + 1);
  },

  showUpgradeModal() {
    this.setData({ isUpgradeModalShow: true });
    app.globalData.isUpgradeModalShow = true;
  },

  onUpgradeClose(e) {
    this.setData({ isUpgradeModalShow: false });
    app.globalData.isUpgradeModalShow = false;

    if (e && e.detail && e.detail.action === 'confirm') {
      // 用户点击了立即升级，弹窗组件内部已做了跳转 recharge 的动作，这里不再强制退出，保持原页面存活
      this._upgradePending = true;
      return;
    }

    wx.showToast({
      title: '试用额度已用完',
      icon: 'none',
      duration: 1000
    });
    setTimeout(() => {
      wx.navigateBack();
    }, 1000);
  },

  async retrySubmitUnfinishedExam() {
    try {
      const cacheKey = this.getUnsubmittedCacheKey();
      const res = await wx.getStorage({ key: cacheKey });
      const unsubmitted = res.data;
      if (unsubmitted && app.globalData.isProduction) {
        await post(api.EXAM_SUBMIT, unsubmitted);
        await wx.removeStorage({ key: cacheKey });
        console.log('[Production] Retry submit exam success.');
      }
    } catch (e) {
      // 捕获 getStorage 报错（通常是没有数据）
    }
  },

  async initExam() {
    // 2. 限额拦截：非VIP是否有试用模考资格
    const hasPermission = await this.checkExamLimit();
    if (!hasPermission) return;

    wx.showLoading({ title: '生成试卷中...', mask: true });
    try {
      let paper = [];
      let durationSeconds = CONSTANTS.DEFAULT_DURATION;
      let currentPassScore = CONSTANTS.DEFAULT_PASS_SCORE;

      if (app.globalData.isProduction) {
        // ========== 生产环境：流式请求 ==========
        // 【白皮书2.6节】：通过后端预热队列获取双轨模考试卷防卡顿
        try {
          // request.js 在 code=200 时直接 resolve(data), 所以 res 本身就是 data 字段
          // 即 res = { questions: [...], durationMinutes: 120, passScore: 60 }
          const res = await get(api.EXAM_PAPER, {
            subjectCode: getSubjectCode(), // P0-1/C8: 携带科目编码实现按科目隔离发卷
            courseId: getCourseId()        // P0-1/C8: 携带科目ID
          });
          const rawQuestions = res.questions || [];
          if (res.durationMinutes) {
              durationSeconds = res.durationMinutes * 60;
          }
          if (res.passScore) {
              currentPassScore = res.passScore;
          }
          
          paper = rawQuestions.map(q => {
            const { displayOptions, displayAnswer } = questionUtils.processOptions(q, true); // 模考模式严禁乱序
            return { ...q, displayOptions, displayAnswer };
          });
        } catch (e) {
          console.error("[Production] 加载模考试卷失败 /api/exam/paper :", e);
          wx.showToast({ title: '获取试卷失败', icon: 'none' });
          return;
        }
      } else {
        // ========== 测试环境：本地全量 JSON ==========
        const allQuestions = await dataLoader.loadData('quiz');
        const shuffled = [...allQuestions].sort(() => 0.5 - Math.random());
        const selected = shuffled.slice(0, CONSTANTS.MOCK_PAPER_LIMIT);
        
        paper = selected.map(q => {
          const { displayOptions, displayAnswer } = questionUtils.processOptions(q, true); 
          return { ...q, displayOptions, displayAnswer };
        });
      }
      
      // 统一处理题目展现状态为 Swiper 结构
      paper = paper.map(q => {
        const formattedContent = questionUtils.formatText(q.content || '');
        const options = (q.displayOptions || []).map(opt => ({ ...opt, selected: false }));
        return { ...q, content: formattedContent, options: options, spendDuration: 0 };
      });

      // 结构校验防御：防由于后端脏数据导致的直接崩溃
      paper = paper.filter(q => q && q.id);

      const grid = paper.map(() => ({ answered: false, selectedPrefix: null }));
      
      if (paper.length === 0) {
        wx.showToast({ title: '暂无可用试题', icon: 'none' });
        return;
      }
      
      // 成功生成可用试卷后，扣除该用户当日的模考使用次数（前端防线）
      this.incrementExamUsage();

      this.setData({
        questions: paper,
        totalCount: paper.length,
        currentIndex: 0,
        questionGrid: grid,
        timeLeft: durationSeconds,
        totalDuration: durationSeconds,
        timeDisplay: this.formatTime(durationSeconds),
        passScore: currentPassScore
      });
      
      this.questionStartTime = Date.now(); // 开始计时第一题
      this.startTimer();
    } catch (error) {
      wx.showToast({ title: '加载失败', icon: 'none' });
    } finally {
      wx.hideLoading();
    }
  },

  startTimer() {
    this.destroyTimer(); // 确保旧的被清理
    this._progressSaveCounter = 0; // C-P1-5: 进度保存计数器
    this.timer = setInterval(() => {
      let left = this.data.timeLeft - 1;
      if (left <= 0) {
        this.destroyTimer();
        this.forceSubmit();
      } else {
        this.setData({
          timeLeft: left,
          timeDisplay: this.formatTime(left)
        });
        // C-P1-5: 每 10 秒自动保存进度
        this._progressSaveCounter = (this._progressSaveCounter || 0) + 1;
        if (this._progressSaveCounter >= 10) {
          this._progressSaveCounter = 0;
          this._saveExamProgress();
        }
      }
    }, 1000);
  },

  formatTime(seconds) {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
  },

  onSelectOption(e) {
    if (this.data.isReviewMode) return; // 复盘模式禁止答题
    
    const qIndex = e.currentTarget.dataset.qindex;
    const optIndex = e.currentTarget.dataset.optindex;
    
    // 修改问题对象中的选项选中状态
    const targetQ = `questions[${qIndex}]`;
    const options = this.data.questions[qIndex].options.map((opt, i) => ({
      ...opt,
      selected: i === optIndex
    }));
    
    const selectedPrefix = options[optIndex].prefix;
    
    // 同步更新答题卡
    const gridTarget = `questionGrid[${qIndex}]`;

    this.setData({
      [`${targetQ}.options`]: options,
      [`${gridTarget}.answered`]: true,
      [`${gridTarget}.selectedPrefix`]: selectedPrefix
    });
    
    // 自动跳下一题 (300毫秒延迟体验更好)
    setTimeout(() => {
      if (this.data.currentIndex < this.data.totalCount - 1) {
        this.setData({ swiperDuration: 300 });
        this.onNextQuestion();
      }
    }, 300);
  },

  onSwiperChange(e) {
    // 累加计算上一道题的用户停留时长（用于底层防乱点判定）
    if (this.questionStartTime && !this.data.isReviewMode) {
      const timeSpent = Date.now() - this.questionStartTime;
      const prevIndex = this.data.currentIndex;
      const targetDurationStr = `questions[${prevIndex}].spendDuration`;
      const oldDuration = this.data.questions[prevIndex].spendDuration || 0;
      
      this.setData({
        [targetDurationStr]: oldDuration + timeSpent
      });
    }

    this.questionStartTime = Date.now(); // 为新滑动到的题重置起点

    this.setData({ 
      currentIndex: e.detail.current 
    });
  },

  onNextQuestion() {
    if (this.data.currentIndex < this.data.totalCount - 1) {
      this.setData({ currentIndex: this.data.currentIndex + 1 });
    }
  },

  onPrevQuestion() {
    if (this.data.currentIndex > 0) {
      this.setData({ currentIndex: this.data.currentIndex - 1 });
    }
  },

  onToggleGrid() {
    this.setData({ showGrid: !this.data.showGrid });
  },

  stopProgation() {
  },

  onJumpToQuestion(e) {
    const index = e.currentTarget.dataset.index;
    this.setData({ 
      swiperDuration: 0, // 关闭动画防眩晕和渲染压力
      currentIndex: index,
      showGrid: false
    });
    
    // 恢复过渡动画供用户正常滑动使用
    setTimeout(() => {
      this.setData({ swiperDuration: 300 });
    }, 50);
  },

  onSubmitExam() {
    // 检查未答题目
    const unanswered = this.data.questionGrid.filter(item => !item.answered).length;
    let content = '确定要交卷吗？';
    if (unanswered > 0) {
      content = `您还有 ${unanswered} 道题未作答，确定要交卷吗？`;
    }
    
    wx.showModal({
      title: '交卷确认',
      content: content,
      success: (res) => {
        if (res.confirm) {
          this.calculateScore();
        }
      }
    });
  },

  forceSubmit() {
    wx.showModal({
      title: '考试结束',
      content: '考试时间已到，系统已自动交卷。',
      showCancel: false,
      success: () => {
        this.calculateScore();
      }
    });
  },

  calculateScore() {
    this.destroyTimer();

    // 结算最后停留在上面的题目的时长
    if (!this.data.isReviewMode && this.questionStartTime) {
      const timeSpent = Date.now() - this.questionStartTime;
      const prevIndex = this.data.currentIndex;
      if (this.data.questions[prevIndex]) {
        this.data.questions[prevIndex].spendDuration += timeSpent;
      }
      this.questionStartTime = null; 
    }
    
    let correct = 0;
    const questionDetails = [];
    this.data.questions.forEach((q, index) => {
      const userAns = this.data.questionGrid[index].selectedPrefix;
      const isCorrect = userAns === q.displayAnswer;
      // 必须有作答且匹配正确才算对
      if (isCorrect && userAns) {
        correct++;
      }
      questionDetails.push({
        questionId: q.id,
        score: (isCorrect && userAns) ? 1 : 0, // P0-5: 保留 score 字段, 后端 ExamAnswerItem.setScore() 会自动填充 isCorrect
        isCorrect: (isCorrect && userAns), // P0-5: 同时传 isCorrect 确保后端双字段兼容
        userAnswer: userAns || '',
        durationMs: q.spendDuration // P0-5: 字段名对齐后端 ExamAnswerItem.durationMs
      });
    });
    
    // 按比例计算百分制分数
    const score = this.data.totalCount > 0 ? Math.round((correct / this.data.totalCount) * 100) : 0;
    const duration = this.data.totalDuration - this.data.timeLeft;
    
    this.setData({
      isSubmitted: true,
      correctCount: correct,
      score: score
    });

    // P1-5: 生成 paperId UUID 用于后端幂等去重
    const paperId = 'exam_' + Date.now() + '_' + Math.random().toString(36).substring(2, 10);

    const payload = {
      type: 'exam', // C10: 区分模考提交与日常提交，后端据此决定"做对的题目不更新日常复习 interval"
      subjectId: getCourseId(), // P0-5: 后端 ExamSubmitDTO.subjectId (Long), 与 courseId 语义等价
      courseId: getCourseId(), // P0-1/C9: 携带科目ID，后端需要此字段将错题注入对应科目的日常复习池
      subjectCode: getSubjectCode(), // 科目编码补充
      paperId: paperId, // P1-5: 幂等去重标识
      score: score,
      correctCount: correct,
      durationSeconds: duration, // P0-5: 字段名对齐后端 ExamSubmitDTO.durationSeconds
      duration: duration, // 兼容保留
      answers: questionDetails, // P0-5: 字段名对齐后端 ExamSubmitDTO.answers
      details: questionDetails, // 兼容保留
      timestamp: Date.now()
    };
    
    if (app.globalData.isProduction) {
      // 【白皮书2.6节】：生产环境全卷上传触发错题等底层流转
      wx.showLoading({ title: '交卷中...', mask: true });
      post(api.EXAM_SUBMIT, payload).then(res => {
        wx.hideLoading();
        console.log('[Production] Exam submitted successfully.');
        // 交卷成功: 清除未提交缓存和进度缓存
        wx.removeStorage({ key: this.getUnsubmittedCacheKey() }).catch(() => {});
        wx.removeStorage({ key: this._getProgressCacheKey() }).catch(() => {});
      }).catch(err => {
        wx.hideLoading();
        wx.showToast({ title: '成绩上传失败，将在下次启动时重试', icon: 'none' });
        console.error('[Production] Exam submit failed', err);
        // C-P1-6 修复: 交卷失败时保存/覆盖缓存, 确保 payload 不丢失
        const cachePayload = {
           subjectId: payload.subjectId,  // P0-5: 后端必需字段
           courseId: payload.courseId,
           subjectCode: payload.subjectCode,
           paperId: payload.paperId,        // P1-5: 幂等去重标识
           durationSeconds: payload.durationSeconds, // P0-5: 字段名对齐
           answers: payload.answers.map(d => ({ 
             questionId: d.questionId, 
             userAnswer: d.userAnswer,
             score: d.score,        // P0-5: 保留 score 供 ExamAnswerItem.setScore() 自动推导 isCorrect
             isCorrect: d.isCorrect, // P0-5: 同时保留 isCorrect
             durationMs: d.durationMs // P0-5: 字段名对齐
           })),
           timestamp: payload.timestamp
        };
        try {
          wx.setStorageSync(this.getUnsubmittedCacheKey(), cachePayload);
        } catch (storageErr) {
          console.error('[Exam] 缓存交卷数据失败:', storageErr);
        }
      });
    } else {
      // 测试记录，供后端参考【白皮书2.6节】数据回流
      console.log('---白皮书约束：模考交卷数据回流，需通过后防线隔离并注入日常错题池---');
      console.log('Exam Submitted (Mock):', payload);
    }
  },

  onReviewMistakes() {
    // 提取复盘所需的状态与渲染参数
    const questions = this.data.questions.map((q, idx) => {
      const userAns = this.data.questionGrid[idx].selectedPrefix;
      const isCorrect = userAns === q.displayAnswer;
      
      const newOptions = q.options.map(opt => {
        let status = '';
        if (opt.prefix === q.displayAnswer) {
          status = 'correct'; // 正确答案一定是绿色
        } else if (opt.prefix === userAns && !isCorrect) {
          status = 'wrong'; // 用户选错了，标红
        }
        return { ...opt, status, selected: false }; // 取消普通的 selected
      });
      return { ...q, options: newOptions };
    });

    // 找到第一道错题（或未答题）的索引
    let firstWrongIndex = 0;
    const firstWrong = this.data.questionGrid.findIndex((g, idx) => g.selectedPrefix !== this.data.questions[idx].displayAnswer);
    if (firstWrong !== -1) {
      firstWrongIndex = firstWrong;
    }

    this.setData({ 
      isReviewMode: true,
      questions,
      swiperDuration: 0,
      currentIndex: firstWrongIndex,
      isSubmitted: false // 强行把页面流转回试卷视图
    });

    // 延时恢复顺滑滑动
    setTimeout(() => {
      this.setData({ swiperDuration: 300 });
    }, 50);
  },

  onExitReview() {
    this.setData({ 
      isReviewMode: false,
      isSubmitted: true // 退出时回到包含分数的成绩单
    });
  },

  // === 题目报错机制 (白皮书3.6节熔断防线) ===
  onReportError() {
    const currentQ = this.data.questions[this.data.currentIndex];
    if (!currentQ || !currentQ.id) return;

    wx.showModal({
      title: '确认上报此题有误？',
      content: '如该题目表述或答案有错误，请上报核实',
      editable: true,
      placeholderText: '请描述错误内容(选填)',
      success: (res) => {
        if (res.confirm) {
          wx.showToast({ title: '已上报', icon: 'success' });
          if (app.globalData.isProduction) {
             post(api.EXAM_QUESTIONS_REPORT, {
               questionId: currentQ.id,
               courseId: getCourseId(), // P0-1: 携带科目ID
               reason: res.content
             }).catch(()=>{});
          }
        }
      }
    });
  },

  onBackToHome() {
    wx.navigateBack();
  }
});