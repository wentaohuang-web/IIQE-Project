const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const { get } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const CONSTANTS = {
  API_URL: api.EXAM_MISTAKES_LIST,
  MOCK_LIMIT: 15,
  TAB_TYPES: {
    TIME: 'time',
    ERROR: 'error',
    CHAPTER: 'chapter'
  },
  LOADING_TIMEOUT: 10000 // 10秒超时防御
};

Page({
  data: {
    mistakes: [], // 错题列表，项含: error_count(错误次数)、last_error_time(最后做错时间)、is_mastered(是否已消灭)
    totalMistakes: 0, // 错题总数（去重后客观存在的薄弱题）
    masteredCount: 0, // 已在后续复习中"秒懂/已掌握"的成绩数量
    currentTab: 'time', // 当前排序维度：time(时间)、error(错数)、chapter(章节)
    isReadonly: false, // B端导师视角：是否处于教员只读模式屏蔽作答记录
    targetUserId: null, // B端导师视角：被查阅的特定徒弟 UID
    isLoginModalShow: false,
    pendingOptions: null,
    // C-P1-9: 难度筛选器 (design.md §3.4)
    selectedDifficulty: 'all', // 'all' | '0' | '1' | '2' | '3'
    allMistakesRaw: [] // 原始完整数据 (筛选前)
  },

  // 抽离请求参数组装器，提升维护性与可拓展性
  _getReqParams() {
    const params = {
      courseId: app.globalData.currentCourseId || '' // C14: 携带科目ID实现科目级数据隔离
    };
    if (this.data.isReadonly && this.data.targetUserId) {
      params.targetUserId = this.data.targetUserId;
    }
    // 后续此处可轻松拓展诸如 page, limit 等分页或筛选参数...
    return params;
  },

  onLoad(options) {
    // 1. 登录验证防线 (仅针对C端学员本人访问时拦截，B端教员带着 targetUserId 查阅时放行/在后端Token校验)
    if (!options.readonly && !app.globalData.isLogin) {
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
      wx.navigateBack();
    }
  },

  onModalClose() {
    this.setData({ isLoginModalShow: false });
    if (!app.globalData.isLogin) {
      wx.navigateBack();
    }
  },

  _internalOnLoad(options) {
    if (options && options.readonly === 'true') {
      this.setData({
        isReadonly: true,
        targetUserId: options.targetUserId || null
      });
      wx.setNavigationBarTitle({ title: '此学生的薄弱点' });
    }
    this.loadMistakes();
  },

  onShow() {
    // 按技术评估报告：教员只读模式下数据不实时变更，直接跳过重刷省性能
    if (!this.data.isReadonly) {
      this.loadMistakes();
    }
  },

  async loadMistakes() {
    wx.showLoading({ title: '加载中...', mask: true });
    
    // 增加超时处理防 loading 假死，提升用户体验
    const loadingTimer = setTimeout(() => {
      wx.hideLoading();
      wx.showToast({ title: '加载超时，请检查网络', icon: 'none' });
    }, CONSTANTS.LOADING_TIMEOUT);

    try {
      let rawMistakes = [];

      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        // 获取错题集接口 /api/mistakes/list，通过 _getReqParams 统一组装参数，增加底层的请求超时配置防御挂死
        const res = await get(CONSTANTS.API_URL, this._getReqParams(), { timeout: CONSTANTS.LOADING_TIMEOUT });
        // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
        if (Array.isArray(res)) {
          rawMistakes = res;
        } else if (res && res.list) {
          rawMistakes = res.list;
        } else if (res && res.data) {
          rawMistakes = Array.isArray(res.data) ? res.data : [];
        }
      } else {
        // ========== 测试环境：使用本地 JSON 模拟数据 ==========
        // 增设由于文件未正常加载的无数据兜底空数组行为，防御 filter 闪退
        const allQuestions = (await dataLoader.loadData('quiz')) || [];
        
        // 模拟生成一些错题数据，如果题库空了直接置空
        rawMistakes = allQuestions.length > 0 
          ? allQuestions.slice(0, CONSTANTS.MOCK_LIMIT).map((q, index) => ({
              ...q,
              error_count: Math.floor(Math.random() * 3) + 1,
              last_error_time: `2026-02-${String(10 + Math.floor(Math.random() * 18))}`, // 生成 10-27 的合法日期防崩溃
              is_mastered: index % 5 === 0 // 模拟部分已消灭(秒懂)
            }))
          : [];
      }

      // 数据洁净度防御 (过滤未配置 id 或者空数据)
      rawMistakes = rawMistakes.filter(q => q && q.id);

      // C-P1-9: 保存完整原始数据, 供难度筛选使用
      this.setData({ allMistakesRaw: rawMistakes });
      this.processAndSetData(rawMistakes);
    } catch (error) {
      console.error('[Mistakes] 加载失败:', error);
      wx.showToast({ title: '获取错题失败', icon: 'none' });
    } finally {
      clearTimeout(loadingTimer);
      wx.hideLoading();
    }
  },

  processAndSetData(data) {
    // 改用深拷贝，防止数据为多层嵌套对象时，修改 sortedData 污染污染核心原始数组
    let sortedData = JSON.parse(JSON.stringify(data));
    let currentTab = this.data.currentTab;

    // 非法 tab 值兜底防御
    if (!Object.values(CONSTANTS.TAB_TYPES).includes(currentTab)) {
      currentTab = CONSTANTS.TAB_TYPES.TIME;
      this.setData({ currentTab });
    }
    
    // 工具函数：安全把后端时间搓揉为纯数字格式，非标准格式兜底返回 0
    const toTimestamp = (dateStr) => {
      const timestamp = new Date(dateStr).getTime();
      return isNaN(timestamp) ? 0 : timestamp;
    };

    if (currentTab === CONSTANTS.TAB_TYPES.TIME) {
      // 按时间倒序：增加了格式化方法容错，防止各种奇葩日期串导致 NaN 重排失效
      sortedData.sort((a, b) => toTimestamp(b.last_error_time) - toTimestamp(a.last_error_time));
    } else if (currentTab === CONSTANTS.TAB_TYPES.ERROR) {
      // 按错数倒序
      sortedData.sort((a, b) => (b.error_count || 0) - (a.error_count || 0));
    } else {
      // 按章节排序 (增加 parseInt 类型容错防御)
      sortedData.sort((a, b) => (parseInt(a.chapter_id) || 0) - (parseInt(b.chapter_id) || 0));
    }

    const mastered = data.filter(item => item.is_mastered).length;

    this.setData({
      mistakes: sortedData,
      totalMistakes: data.length,
      masteredCount: mastered
    });
  },

  // C-P1-9: 难度筛选 (design.md §3.4)
  onDifficultyFilter(e) {
    const diff = e.currentTarget.dataset.difficulty || 'all';
    if (this.data.selectedDifficulty === diff) return;
    this.setData({ selectedDifficulty: diff });
    // 从完整原始数据重新筛选
    let filtered = this.data.allMistakesRaw;
    if (diff !== 'all') {
      filtered = filtered.filter(q => String(q.difficulty) === diff);
    }
    this.processAndSetData(filtered);
  },

  switchTab(e) {
    const tab = e.currentTarget.dataset.tab;
    // 重复点击防御 以及 恶意传入脏乱常量打穿防御墙双向拦截
    if (!Object.values(CONSTANTS.TAB_TYPES).includes(tab) || this.data.currentTab === tab) {
      return; 
    }
    
    this.setData({ currentTab: tab });
    this.processAndSetData(this.data.mistakes);
  },

  goToDetail(e) {
    const id = e.currentTarget.dataset.id;
    // 数据洁净防御：确保序列全部合规，并且利用 slice 强切截流避免微信 setStorageSync 单KEY>1MB 的限制导致的缓存失败宕机（这里限制每次提供前 500 个序列）
    const ids = this.data.mistakes.filter(q => q && q.id).map(q => q.id).slice(0, 500);
    // 更新持久化缓存以供 study 页面序列拉取
    wx.setStorageSync('studyListIds', ids);
    
    // 跳转到题目详情页或练习页。增加 encodeURIComponent 防御特殊字符打断 query 解析
    let url = `/pages/study/study?mode=mistake&id=${encodeURIComponent(id)}`;
    if (this.data.isReadonly) {
      url += `&readonly=true&targetUserId=${encodeURIComponent(this.data.targetUserId)}`;
    }
    wx.navigateTo({ url });
  },

  practiceQuestion(e) {
    this.goToDetail(e); // 修复冗余重复代码，指向同一逻辑
  },

  goBack() {
    wx.navigateBack();
  }
});