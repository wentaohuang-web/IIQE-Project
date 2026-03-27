const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const questionUtils = require('../../utils/questionUtils.js');
const { get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关，禁止各页面独立声明
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const STORAGE_KEYS = {
  CURRENT_QUEUE: 'current_study_queue',
  CURRENT_INDEX: 'current_study_index',
  RETRY_QUEUE: 'study_retry_queue',
  SUBMIT_LOGS: 'submit_logs',
  STUDY_LIST_IDS: 'studyListIds',
  USER_INFO: 'userInfo'
};

const CONSTANTS = {
  PRELOAD_TRIGGER: 3,
  MOCK_BATCH_LIMIT: 50,
  MASTERED_SCORE: 2,
  UNDO_COUNTDOWN: 5,
  MAX_CLICK_DURATION: 0, // 防系统时间跳变保护
  INIT_BATCH_SIZE: 20, // 初始加载题量
  PRELOAD_SIZE: 10 // C-P1-4 修复: 单次预加载题量从 3 提升到 10, 减少用户等待
};

// P0-1: 获取当前科目ID的统一入口
function getCourseId() {
  return app.globalData.currentCourseId || wx.getStorageSync('currentCourseId') || '';
}
function getSubjectCode() {
  return app.globalData.currentSubjectCode || wx.getStorageSync('currentSubjectCode') || '';
}

Page({
  isPreloading: false, // 声明非响应式变量，记录是否正在预加载中
  data: {
    studyMode: 'mix',
    targetQuestionId: null,
    isReadonly: false, 
    targetUserId: null, 
    studyListIds: [], 
    
    questionQueue: [], // The formatted array for Swiper
    currentIndex: 0, 
    totalCount: 0, 
    correctCount: 0, 
    isFinished: false, 

    showUndoToast: false,
    undoCountdown: 5,
    undoTimer: null,
    isUpgradeModalShow: false,
    isLoginModalShow: false,
    
    // 待恢复的 onLoad 参数缓存
    pendingOptions: null,
  },

  /**
   * 生成当前用户与模式深度隔离的本地缓存 Key (避免切号/切模式导致数据串乱)
   */
  getQueueCacheKey(type) {
    const userInfo = wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {};
    const uid = userInfo.id || 'guest';
    const mode = this.data.studyMode || 'mix';
    return `${type}_${uid}_${mode}`;
  },

  /**
   * 获取当前题目实例
   * @returns {Object|null}
   */
  getCurrentQuestion() {
    return this.data.questionQueue[this.data.currentIndex] || null;
  },

  /**
   * 清除撤销定时器
   */
  clearUndoTimer() {
    if (this.undoTimer) {
      clearInterval(this.undoTimer);
      this.undoTimer = null;
    }
  },

  /**
   * 被通用请求拦截器 (request.js: code 204/205) 调用的升级弹窗唤起方法
   * 确保生产环境拦截控制权由后端把控
   */
  showUpgradeModal() {
    this.setData({ isUpgradeModalShow: true });
    app.globalData.isUpgradeModalShow = true;
  },

  /**
   * 检查用户每日刷题上限限制
   * @returns {boolean} 检查是否可以通过
   */
  checkDailyLimit() {
    const userInfo = wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {};
    const memberType = userInfo.member_type || 'trial';
    // 生产环境中，额度可由登录时的 userInfo.daily_limit 下发；若无则兜底为20
    const dailyLimit = userInfo.daily_limit || 20;

    if (memberType === 'vip') return true;

    // 前端本地计次验证，作为减轻服务器压力的“第一层拦截”。
    // 生产环境中，真正的核心防线在后端（后端若记录超限，会返回204状态码触发 showUpgradeModal）
    const today = new Date().toLocaleDateString('en-CA'); 
    const limitKey = `study_num_${today}`;
    const todayCount = wx.getStorageSync(limitKey) || 0;

    if (todayCount >= dailyLimit) {
      this.showUpgradeModal();
      return false;
    }
    return true;
  },

  /**
   * 增加每日刷题次数统计
   */
  incrementDailyCount() {
    if (this.data.isReadonly) return;
    if (!app.globalData.isLogin) return; // 补充登陆判断
    
    const userInfo = wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {};
    if (userInfo.member_type === 'vip') return;

    const today = new Date().toLocaleDateString('en-CA');
    const limitKey = `study_num_${today}`;
    let todayCount = wx.getStorageSync(limitKey) || 0;
    wx.setStorageSync(limitKey, todayCount + 1);
  },

  onUpgradeClose(e) {
    this.setData({ isUpgradeModalShow: false });
    app.globalData.isUpgradeModalShow = false;

    // 如果用户点击了“立即升级”且弹窗发生了跳转动作，则不需要强制退出当前作答页。
    // 这样用户充值后或者放弃充值返回，都在这个页面。
    if (e && e.detail && e.detail.action === 'confirm') {
      return; 
    }

    // 否则（用户点击了蒙层或X取消升级），由于非VIP限额已满，无法继续答题。系统强行中止并退回到课程主页。
    wx.showToast({
      title: '试用额度已用完',
      icon: 'none',
      duration: 1500
    });
    
    setTimeout(() => {
      wx.switchTab({
        url: '/pages/course/course',
        fail: () => {
          wx.navigateBack();
        }
      });
    }, 1200);
  },

  onLoad(options) {
    const isReadonly = options.readonly === 'true';
    if (!isReadonly && !app.globalData.isLogin) {
      wx.showToast({
        title: '请先登录',
        icon: 'none',
        duration: 2000
      });
      this.setData({
        isLoginModalShow: true,
        pendingOptions: options
      });
      return;
    }

    this._internalOnLoad(options);
  },

  onLoginSuccess() {
    this.setData({ isLoginModalShow: false });
    if (this.data.pendingOptions) {
      this._internalOnLoad(this.data.pendingOptions);
      this.setData({ pendingOptions: null });
    }
  },

  onLoginCancel() {
    this.setData({ isLoginModalShow: false });
    if (!app.globalData.isLogin) {
      wx.navigateBack({ fail: () => wx.switchTab({ url: '/pages/course/course' }) });
    }
  },

  onModalClose() {
    this.setData({ isLoginModalShow: false });
    if (!app.globalData.isLogin) {
      wx.navigateBack({ fail: () => wx.switchTab({ url: '/pages/course/course' }) });
    }
  },

  _internalOnLoad(options) {
    const isReadonly = options.readonly === 'true';

    if (!isReadonly && !this.checkDailyLimit()) {
      return;
    }

    const studyListIds = wx.getStorageSync(STORAGE_KEYS.STUDY_LIST_IDS) || [];
    wx.removeStorageSync(STORAGE_KEYS.STUDY_LIST_IDS);

    let mode = options.mode || 'mix';    if (isReadonly) {
      mode = 'browse';
    }

    this.setData({
      studyMode: mode,
      targetQuestionId: options.id || null,
      studyListIds: studyListIds,
      isReadonly: isReadonly,
      targetUserId: options.targetUserId || null
    });

    const titleMap = {
      'mix': '智能刷题',
      'mistake': '错题练习',
      'favorite': '收藏练习',
      'browse': '题库练习'
    };
    wx.setNavigationBarTitle({
      title: isReadonly ? '他的作答分析' : (titleMap[mode] || '智能刷题')
    });

    this.initStudySession();
  },

  onShow() {
    this.retrySubmitFromQueue();
  },

  onHide() {
    this.clearUndoTimer();
  },

  onUnload() {
    this.clearUndoTimer();
  },

  async initStudySession() {
    wx.showLoading({ title: '加载题目中...' });
    try {
      if (this.data.studyMode === 'mix' && !this.data.isReadonly) {
        const savedQueue = wx.getStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_QUEUE));
        const savedIndex = wx.getStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_INDEX));
        if (savedQueue && savedQueue.length > 0) {
          this.setData({
            questionQueue: savedQueue,
            totalCount: savedQueue.length,
            currentIndex: savedIndex || 0
          });
          return;
        }
      }

      let batch = [];
      
      if (app.globalData.isProduction) {
        // ========== 生产环境：流式请求 ==========
        if (this.data.targetQuestionId) {
          // 如果带有目标ID（例如从错题本进入），通知后端这是复习指定题目
          console.warn("[Production] Requesting specific question/list...");
          try {
            const res = await get(api.EXAM_QUESTIONS_BATCH, {
              action: 'init', // P1-3: 统一为 init/preload 语义
              courseId: getCourseId(), // P0-1: 科目隔离
              targetId: this.data.targetQuestionId,
              studyListIds: this.data.studyListIds || [] // P1-2: 保持数组格式
            });
            // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
            batch = Array.isArray(res) ? res : (res && res.data ? res.data : []);
          } catch (e) {
            console.error("加载题目失败", e);
          }
        } else {
          // 普通刷题，拉取初始批次
          try {
            const res = await get(api.EXAM_QUESTIONS_BATCH, {
              action: 'init', // P1-3: 统一为 init/preload 语义
              courseId: getCourseId(), // P0-1: 科目隔离
              limit: CONSTANTS.INIT_BATCH_SIZE
            });
            // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
            batch = Array.isArray(res) ? res : (res && res.data ? res.data : []);
          } catch (e) {
            console.error("加载题目失败", e);
          }
        }
      } else {
        // ========== 测试环境：本地全量 JSON ==========
        const allQuestions = await dataLoader.loadData('quiz');
        const questionMap = Object.fromEntries(allQuestions.map(q => [q.id, q]));

        if (this.data.targetQuestionId) {
          if (this.data.studyListIds && this.data.studyListIds.length > 0) {
            const startIndex = this.data.studyListIds.indexOf(this.data.targetQuestionId);
            if (startIndex !== -1) {
              const idsToLoad = this.data.studyListIds.slice(startIndex);
              const idsBatch = idsToLoad.slice(0, CONSTANTS.MOCK_BATCH_LIMIT);
              batch = idsBatch.map(id => questionMap[id]).filter(Boolean);
            } else {
              const targetQ = questionMap[this.data.targetQuestionId];
              if (targetQ) batch = [targetQ];
            }
          } else {
            const targetQ = questionMap[this.data.targetQuestionId];
            if (targetQ) batch = [targetQ];
          }
        } else {
          const shuffled = [...allQuestions].sort(() => 0.5 - Math.random());
          batch = shuffled.slice(0, CONSTANTS.INIT_BATCH_SIZE);
        }
      }
      
      // 数据校验增强：排除可能结构错误的题目数据
      batch = (batch || []).filter(q => q && q.id);

      if (batch.length === 0) {
        wx.showToast({ title: '暂无可用试题', icon: 'none' });
        return;
      }

      const questionQueue = batch.map(q => this.formatQuestion(q));      this.setData({
        questionQueue: questionQueue,
        totalCount: questionQueue.length,
        currentIndex: 0
      });

      this.persistLocalQueue();
    } catch (error) {
      wx.showToast({ title: '加载失败', icon: 'none' });
    } finally {
      wx.hideLoading();
    }
  },

  /**
   * 格式化题目数据以适应前端渲染需求
   * @param {Object} q 原始题目数据 
   * @returns {Object} 格式化后的题目数据
   */
  formatQuestion(q) {
    let current = { ...q };

    current.content = questionUtils.formatText(current.content);
    const { displayOptions, displayAnswer } = questionUtils.processOptions(current, false); 
    
    let optionsWithStatus = displayOptions.map(opt => ({
      ...opt,
      status: ''
    }));

    let hasAnswered = false;
    let isAnswerCorrect = false;

    if (this.data.studyMode === 'browse') {
      hasAnswered = true;
      isAnswerCorrect = true; 
      optionsWithStatus = optionsWithStatus.map(opt => {
        if (opt.originalPrefix === current.answer) {
          return { ...opt, status: 'correct' };
        }
        return opt;
      });
    }

    return {
      ...current,
      uid: current.id + '_' + Math.random().toString(36).substring(2, 11),
      displayAnswer,
      options: optionsWithStatus,
      hasAnswered,
      isAnswerCorrect,
      isFavorited: current.isFavorited || false,
      startTime: Date.now()
    };
  },

  onSwiperChange(e) {
    // 处理用户手动滑动
    if (e.detail.source === 'touch') {
      const newIndex = e.detail.current;
      const oldIndex = this.data.currentIndex;
      const currentQuestion = this.getCurrentQuestion();

      // 禁止向后滑动（返回上一题）
      if (newIndex < oldIndex) {
        wx.showToast({ title: '不能返回上一题', icon: 'none', duration: 1000 });
        this.setData({ currentIndex: oldIndex });
        return;
      }

      // 禁止在未答题时向前滑动（跳到下一题）
      if (newIndex > oldIndex && !currentQuestion.hasAnswered) {
        wx.showToast({ title: '请先完成本题', icon: 'none', duration: 1000 });
        this.setData({ currentIndex: oldIndex });
        return;
      }
    }

    const newIndex = e.detail.current;
    let queue = this.data.questionQueue;
    
    if (queue[newIndex] && !queue[newIndex].hasAnswered) {
      queue[newIndex].startTime = Date.now();
    }
    
    this.setData({ 
      currentIndex: newIndex,
      questionQueue: queue
    });
    this.persistLocalQueue();

    if (this.data.totalCount - newIndex <= CONSTANTS.PRELOAD_TRIGGER) {
      this.preloadQuestions();
    }
  },

  /**
   * 处理用户选择选项操作
   * @param {Object} e 点击事件对象
   */
  onSelectOption(e) {
    const qIndex = e.currentTarget.dataset.qindex;
    const selectedIndex = e.currentTarget.dataset.index;
    
    let questionQueue = this.data.questionQueue;
    let current = questionQueue[qIndex];
    
    if (current.hasAnswered) return;

    const options = current.options;
    const selectedOption = options[selectedIndex];
    const isCorrect = selectedOption.originalPrefix === current.answer;

    options.forEach(opt => {
      if (opt.originalPrefix === current.answer) {
        opt.status = 'correct'; 
      } else if (opt.prefix === selectedOption.prefix && !isCorrect) {
        opt.status = 'wrong'; 
      }
    });

    current.options = options;
    current.hasAnswered = true;
    current.isAnswerCorrect = isCorrect;

    this.setData({
      ['questionQueue[' + qIndex + ']']: current,
      correctCount: isCorrect ? this.data.correctCount + 1 : this.data.correctCount
    });

    const duration = Date.now() - current.startTime;
    
    // 第三方评价建议3：防乱点过滤应具备容错性，避免绝对的3000ms拦截正常极速答题。
    // 这里前端仅负责如实上报 duration，由后端结合用户平均用时和正确率来综合判断是否为"乱点"。
    // 另外加入底线保护，防止异常的小于0的耗时（如系统时间跳变）
    const safeDuration = Math.max(CONSTANTS.MAX_CLICK_DURATION, duration);
    
    const score = isCorrect ? 1 : 0;

    this.submitResult(current.id, score, safeDuration);

    if (!isCorrect) {
      // 通过 JSON.parse 做到深度拷贝简单数据结构即可满足题目复制需求
      const qCopy = JSON.parse(JSON.stringify(current)); 
      qCopy.uid = current.id + '_copy_' + Date.now();
      qCopy.hasAnswered = false;
      qCopy.isAnswerCorrect = false;
      qCopy.startTime = Date.now();
      qCopy.options.forEach(o => o.status = '');

      questionQueue.push(qCopy);
      
      this.setData({ 
        questionQueue,
        totalCount: questionQueue.length
      });
    }
    
    this.persistLocalQueue();

    this.incrementDailyCount();
    if (!this.checkDailyLimit()) {
      return;
    }
  },

  /**
   * 检查是否已经答完当前队列里的所有题目，并更新最终的结束状态
   */
  checkFinish() {
        if (!this.data.questionQueue || this.data.questionQueue.length === 0) {
            this.setData({ isFinished: true, correctPercent: 0 });
            wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_QUEUE));
            wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_INDEX));
            return;
        }

        const currentQ = this.getCurrentQuestion();
        if (!currentQ || (this.data.currentIndex >= this.data.questionQueue.length - 1 && currentQ.hasAnswered)) {
            this.setData({
                isFinished: true,
                correctPercent: this.data.totalCount > 0 ? Math.round((this.data.correctCount / this.data.totalCount) * 100) : 0
            });
            wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_QUEUE));
            wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_INDEX));
        }
  },

  /**
   * 将当前的刷题进度通过异步持久化存储
   */
  persistLocalQueue() {
    if (!this.data.isReadonly && this.data.questionQueue && this.data.questionQueue.length > 0) {
      wx.setStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_QUEUE), this.data.questionQueue);
      wx.setStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_INDEX), this.data.currentIndex);
    } else if (this.data.questionQueue && this.data.questionQueue.length === 0) {
      wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_QUEUE));
      wx.removeStorageSync(this.getQueueCacheKey(STORAGE_KEYS.CURRENT_INDEX));
    }
  },

  getRetryCacheKey() {
    const userInfo = wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {};
    const uid = userInfo.id || 'guest';
    return `${STORAGE_KEYS.RETRY_QUEUE}_${uid}`;
  },

  submitResult(questionId, score, duration) {
    if (this.data.isReadonly) return;

    // P0-1: 携带 courseId 实现科目级数据隔离
    // P0-8: 增加 subjectId 字段, 与后端 AnswerSubmitDTO.subjectId 对齐
    // P1-1: 增加 clientSubmitId 幂等键防重复提交
    const userInfo = wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {};
    const courseId = getCourseId();
    const clientSubmitId = `${userInfo.id || 'guest'}:${courseId}:${questionId}:${Date.now()}`;
    const payload = { questionId, subjectId: courseId, courseId, score, duration, timestamp: Date.now(), clientSubmitId };     
    console.log('Submit:', payload);

    if (app.globalData.isProduction) {
      // ========== 生产环境：真实提交上报 ==========
      post(api.EXAM_STUDY_SUBMIT, payload, { showLoading: false }).then(res => {
        console.log('[Production] Submit success:', res);
        // P1-9: 如果后端返回了剩余额度，同步更新本地计数
        if (res && res.remainingQuota !== undefined) {
          const today = new Date().toLocaleDateString('en-CA');
          const limitKey = `study_num_${today}`;
          const dailyLimit = (wx.getStorageSync(STORAGE_KEYS.USER_INFO) || {}).daily_limit || 20;
          wx.setStorageSync(limitKey, Math.max(0, dailyLimit - res.remainingQuota));
        }
      }).catch(err => {
        console.warn(`[Production] Submit failed for QID ${questionId}:`, err);
        this.pushToRetryQueue(payload);
      });
    } else {
      // ========== 测试环境：由于是纯本地测试，我们仅保存不发送 ==========
      wx.getNetworkType({
        success: (res) => {
          if (res.networkType === 'none') {
            this.pushToRetryQueue(payload);
          }
        }
      });

      // P1-10: 测试日志严格隔离在非生产环境内
      let logs = wx.getStorageSync(STORAGE_KEYS.SUBMIT_LOGS) || [];
      logs.push({ questionId, score, duration, timestamp: Date.now() });
      wx.setStorageSync(STORAGE_KEYS.SUBMIT_LOGS, logs);
    }
  },

  /**
   * 自动重试发送请求队列
   */
  retrySubmitFromQueue() {
    if (!app.globalData.isProduction) return;
    const key = this.getRetryCacheKey();
    const retryQueue = wx.getStorageSync(key) || [];
    if (retryQueue.length === 0) return;

    wx.getNetworkType({
      success: async (res) => {
        if (res.networkType !== 'none') {
           const remaining = [];
           // 分批或流式发送避免重试队列过频阻塞网络
           for (const payload of retryQueue) {
             try {
               await post(api.EXAM_STUDY_SUBMIT, payload, { showLoading: false });
             } catch(e) {
               remaining.push(payload);
             }
           }
           
           if (remaining.length !== retryQueue.length) {
              wx.setStorageSync(key, remaining);
           } else if (remaining.length === 0) {
              wx.removeStorageSync(key);
           }
        }
      }
    });
  },

  /**
   * 将失败的提交结果压入重试队列
   * @param {Object} payload 提交的数据 
   */
  pushToRetryQueue(payload) {
    const key = this.getRetryCacheKey();
    let retryQueue = wx.getStorageSync(key) || [];
    // 防缓存爆炸：如果重试队列超过 200 条，丢弃最早的
    if (retryQueue.length > 200) {
      retryQueue.shift();
    }
    retryQueue.push(payload);
    wx.setStorageSync(key, retryQueue);
    console.log('网络断开或提交失败，已存入本地重试队列:', payload.questionId);
  },

  /**
   * C2: 挂起/跳过机制 —— 设计书 §3.2 规定："提供暂时跳过/挂起机制，
   * 允许难题被压入更深的缓存而非在当前死锁"。
   * 将当前未答题从原位置移除，插入到当前位置后方 SUSPEND_OFFSET 处，
   * 不影响答题计数，也不触发提交。
   */
  onSkipQuestion() {
    const current = this.getCurrentQuestion();
    if (!current || current.hasAnswered) return; // 已答过的题不能跳过
    if (this.data.isReadonly) return;

    const SUSPEND_OFFSET = 5; // 挂起深度：推迟 5 题后再出现
    let queue = this.data.questionQueue.slice();
    const idx = this.data.currentIndex;

    // 从当前位置取出
    const [removed] = queue.splice(idx, 1);
    // 标记为被挂起过（可选：用于 UI 标识）
    removed._suspended = true;

    // 计算插入位置：当前位置 + SUSPEND_OFFSET，但不超过队尾
    const insertAt = Math.min(idx + SUSPEND_OFFSET, queue.length);
    queue.splice(insertAt, 0, removed);

    // currentIndex 保持不变（因为取出后后面的题自动前移了一位到当前位置）
    // 但如果取出后队列变短导致 currentIndex 越界，需校正
    const newIndex = Math.min(idx, queue.length - 1);

    this.setData({
      questionQueue: queue,
      totalCount: queue.length,
      currentIndex: newIndex
    });
    this.persistLocalQueue();

    wx.showToast({
      title: '已跳过，稍后再练',
      icon: 'none',
      duration: 1000
    });
  },

  onNextQuestion() {
    if (this.data.currentIndex < this.data.questionQueue.length - 1) {
      this.setData({
        currentIndex: this.data.currentIndex + 1
      });
    } else {
      this.checkFinish();
    }
  },

  onMastered(e) {
    let current = this.getCurrentQuestion();
    if (e.currentTarget.dataset.qindex !== undefined) {
      current = this.data.questionQueue[e.currentTarget.dataset.qindex];
    }
    if (!current) return;
    const duration = Date.now() - current.startTime;
    const masteredId = current.id;

    this.submitResult(masteredId, CONSTANTS.MASTERED_SCORE, duration);

    // P1-4: 秒懂后清除队列中所有同ID副本（包括因答错产生的尾部复制），
    // 避免已秒懂的题目再次出现
    let cleanedQueue = this.data.questionQueue.filter((q, idx) => {
      // 保留当前正在展示的这道题（它即将被 onNextQuestion 跳过）
      if (idx === this.data.currentIndex) return true;
      return q.id !== masteredId;
    });
    // 如果清理后 currentIndex 越界，校正
    let newIndex = this.data.currentIndex;
    if (newIndex >= cleanedQueue.length) {
      newIndex = Math.max(0, cleanedQueue.length - 1);
    }
    this.setData({
      questionQueue: cleanedQueue,
      totalCount: cleanedQueue.length,
      currentIndex: newIndex,
      showUndoToast: true,
      undoCountdown: CONSTANTS.UNDO_COUNTDOWN,
      lastMasteredId: masteredId
    });
    this.persistLocalQueue();

    this.undoTimer = setInterval(() => {
      let count = this.data.undoCountdown - 1;
      if (count <= 0) {
        this.clearUndoTimer();
        this.setData({ showUndoToast: false, lastMasteredId: null });
      } else {
        this.setData({ undoCountdown: count });
      }
    }, 1000);

    this.onNextQuestion();
  },

  onUndo() {
    clearInterval(this.undoTimer);
    
    const targetId = this.data.lastMasteredId;
    this.setData({ showUndoToast: false, lastMasteredId: null });

    if (targetId && app.globalData.isProduction) {
      post(api.EXAM_STUDY_UNDO, { questionId: targetId }, { showLoading: false }).catch(e => console.warn('Undo failed', e));
    }
    wx.showToast({ title: '已撤销秒懂', icon: 'success', duration: 1500 });
  },

  // === 题目报错机制 ===
  onReportError() {
    const currentQuestion = this.getCurrentQuestion();
    if (!currentQuestion || !currentQuestion.id) return;

    wx.showModal({
      title: '确认上报此题有误？',
      content: '', // 如果 editable 为 true，content 会作为输入框默认值，需要置空才能显示 placeholderText
      editable: true,
      placeholderText: '请描述错误内容(选填)',
      success: (res) => {
        if (res.confirm) {
          const reason = res.content || '用户未填写原因';
          
          if (app.globalData.isProduction) {
            post(api.EXAM_QUESTIONS_REPORT, { 
              questionId: currentQuestion.id, 
              courseId: getCourseId(), // P0-1: 携带科目ID
              reason: reason 
            }, { showLoading: false }).catch(e => console.error('报错失败', e));
          }
          
          wx.showToast({ title: '上报成功', icon: 'success' });

          // 移出练习队列 (过滤掉该编号的所有实例，防止错题入底的副本残留)
          const reportedId = currentQuestion.id;
          let newQueue = this.data.questionQueue.filter(q => q.id !== reportedId);
          
          // 如果该题此前已经被答对，我们需要将它从 correctCount 中抹除
          let newCorrectCount = this.data.correctCount;
          if (currentQuestion.hasAnswered && currentQuestion.isAnswerCorrect) {
              newCorrectCount = Math.max(0, newCorrectCount - 1);
          }

          // 如果删减后队伍空了，触发结算
          if (newQueue.length === 0) {
            this.setData({
              questionQueue: newQueue,
              isFinished: true,
              totalCount: newQueue.length,
              correctCount: newCorrectCount
            });
            this.persistLocalQueue();
            return;
          }

          // 维持 currentIndex 的合法性
          let newCurrentIndex = this.data.currentIndex;
          if (newCurrentIndex >= newQueue.length) {
            newCurrentIndex = newQueue.length - 1;
          }

          this.setData({
            questionQueue: newQueue,
            totalCount: newQueue.length,
            correctCount: newCorrectCount,
            currentIndex: newCurrentIndex
          });
          
          // 重新防斩杀持久化
          this.persistLocalQueue();
        }
      }
    });
  },

  // === 工具函数 ===
  onToggleFavorite(e) {
    const qIndex = e.currentTarget.dataset.qindex !== undefined ? e.currentTarget.dataset.qindex : this.data.currentIndex;
    if(qIndex === undefined || !this.data.questionQueue[qIndex]) return;      

    let queue = this.data.questionQueue;
    queue[qIndex].isFavorited = !queue[qIndex].isFavorited;
    this.setData({
      ['questionQueue[' + qIndex + '].isFavorited']: queue[qIndex].isFavorited
    });

    if (app.globalData.isProduction) {
      post(api.EXAM_FAVORITES_TOGGLE, { questionId: queue[qIndex].id, courseId: getCourseId() }, { showLoading: false }).catch(e => console.warn('Favorite failed', e));
    }

    wx.showToast({
      title: queue[qIndex].isFavorited ? '已收藏' : '已取消收藏',
      icon: 'none'
    });
  },

  onAskAI(e) {
    wx.showLoading({ title: 'AI思考中...' });
    setTimeout(() => {
      wx.hideLoading();
      wx.showModal({
        title: 'AI 智能解析',
        content: 'AI助手功能开发中...\n\n这里将显示本题的详细AI解析，帮助你更好地理解知识点。',
        showCancel: false,
        confirmText: '我知道了'
      });
    }, 800);
  },

  onBackToHome() {
    wx.navigateBack();
  },

  onContinuePractice() {
    if (this.data.targetQuestionId) {
      wx.navigateBack();
      return;
    }

    this.setData({
      correctCount: 0,
      isFinished: false,
      currentIndex: 0
    });
    this.initStudySession();
  },

  async preloadQuestions() {
    if (this.isPreloading || this.data.isReadonly || this.data.studyMode !== 'mix') return;
    
    this.isPreloading = true;
    try {
      let batch = [];

      if (app.globalData.isProduction) {
        // ========== 生产环境：流式请求 ==========
        const excludeIds = this.data.questionQueue.map(q => q.id); // 获取当前已有题目，避免重复发放
        try {
          const res = await get(api.EXAM_QUESTIONS_BATCH, {
            action: 'preload', // P1-3: 使用 preload 语义区分
            courseId: getCourseId(), // P0-1: 科目隔离
            limit: CONSTANTS.PRELOAD_SIZE,
            excludeIds: excludeIds // P1-2: 直接传数组，由 request.js 序列化
          }, { showLoading: false });
          // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
          batch = Array.isArray(res) ? res : (res && res.data ? res.data : []);
        } catch (e) {
          console.warn('[Production] Preload failed from server:', e);
        }
      } else {
        // ========== 测试环境：本地全量 JSON ==========
        const excludeIds = this.data.questionQueue.map(q => q.id);
        const allQuestions = await dataLoader.loadData('quiz');
        const available = allQuestions.filter(q => !excludeIds.includes(q.id));
        const shuffled = available.sort(() => 0.5 - Math.random());
        batch = shuffled.slice(0, CONSTANTS.PRELOAD_SIZE);
      }

      if (batch.length > 0) {
        const formattedBatch = batch.map(q => this.formatQuestion(q));
        const newQueue = this.data.questionQueue.concat(formattedBatch);
        this.setData({
          questionQueue: newQueue,
          totalCount: this.data.totalCount + batch.length
        });
        this.persistLocalQueue();
      }
    } catch (e) {
      console.warn('Preload failed', e);
      wx.showToast({ title: '加载更多题目失败，稍后尝试', icon: 'none' });
    } finally {
      this.isPreloading = false;
    }
  }
})
