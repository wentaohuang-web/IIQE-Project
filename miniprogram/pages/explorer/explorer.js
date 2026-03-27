const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const { get } = require('../../utils/request.js');
const api  = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const CONSTANTS = {
  API_URL: api.EXAM_QUESTIONS_LIST, // 获取题库全览/指定状态题目列表
  LOADING_TIMEOUT: 10000, // 10秒超时防御
  FILTER_ALL: 'all', // 筛选全部的默认值
  QUESTION_STATUS: { // 题目状态枚举
    NEW: 'new',
    LEARNING: 'learning',
    MASTERED: 'mastered'
  }
};

Page({
  data: {
    allQuestions: [],
    filteredQuestions: [],

    searchQuery: '', // 搜索关键词

    chapters: [{ id: 'all', name: '全部章节' }],
    chapterIndex: 0,

    statuses: [
      { id: CONSTANTS.FILTER_ALL, name: '全部状态' },
      { id: CONSTANTS.QUESTION_STATUS.NEW, name: '未做过' },
      { id: CONSTANTS.QUESTION_STATUS.LEARNING, name: '待复习' },
      { id: CONSTANTS.QUESTION_STATUS.MASTERED, name: '已掌握' }
    ],
    statusIndex: 0,

    // C-P1-9: 难度筛选器 (design.md §3.4)
    difficulties: [
      { id: CONSTANTS.FILTER_ALL, name: '全部难度' },
      { id: '0', name: '★ 简单' },
      { id: '1', name: '★★ 普通' },
      { id: '2', name: '★★★ 较难' },
      { id: '3', name: '★★★★ 困难' }
    ],
    difficultyIndex: 0,

    isLoading: true,
    noResult: false // 新增无结果提示状态
  },

  onLoad() {
    // 登录验证防线 (全量数据需防爬，即使是随意浏览也建议带 token 获取自身的状态印记)
    if (!app.globalData.isLogin) {
      wx.showToast({
        title: '请先登录',
        icon: 'none',
        duration: 2000
      });
      // 优化：未登录时展示登录弹窗闭环而非闪退，保证浏览业务不被硬切断
      const pages = getCurrentPages();
      const currentPage = pages[pages.length - 1];
      if (currentPage && typeof currentPage.showLoginModal === 'function') {
        currentPage.showLoginModal();
      } else {
        setTimeout(() => { wx.navigateBack(); }, 2000);
      }
      return;
    }
    this.loadData();
  },

  async loadData() {
    wx.showLoading({ title: '加载中...', mask: true });
    this.setData({ isLoading: true });

    // 增加超时处理防 loading 假死，提升用户体验
    const loadingTimer = setTimeout(() => {
      wx.hideLoading();
      this.setData({ isLoading: false });
      wx.showToast({ title: '加载超时，请检查网络', icon: 'none' });
    }, CONSTANTS.LOADING_TIMEOUT);

    try {
      let rawData = [];

      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        const res = await get(CONSTANTS.API_URL, {
          courseId: app.globalData.currentCourseId || '' // P0-1: 携带科目ID实现科目隔离
        }, { timeout: CONSTANTS.LOADING_TIMEOUT });
        // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
        // 后端 CQuestionController.list() 返回 { list:[...], total:N, page:N, pageSize:N }
        if (res && res.list) {
          rawData = res.list;
        } else if (Array.isArray(res)) {
          rawData = res;
        } else if (res && res.rows) {
          // request.js 对 rows != null 返回 {total, rows, code}
          rawData = res.rows;
        } else {
          rawData = [];
        }
      } else {
        // ========== 测试环境：使用本地 JSON 模拟数据 ==========
        const data = (await dataLoader.loadData('quiz')) || [];

        // 模拟状态数据 (给数据贴学习标签)
        rawData = data.map((q, index) => {
          let status = 'new';
          let statusText = '未做过';
          if (index % 7 === 0) {
            status = 'mastered';
            statusText = '已掌握';
          } else if (index % 3 === 0) {
            status = 'learning';
            statusText = '待复习';
          }

          return {
            ...q,
            status,
            statusText
          };
        });
      }

      // 数据洁净度防御 (过滤未配置 id 或者空数据)
      const processedData = rawData.filter(q => q && q.id);

      // 提取所有章节 (从当前下发的数据池中反向归集可用的筛选章节)
      const chapterSet = new Set();
      const chapterMap = new Map();
      processedData.forEach(q => {
        // 容错处理：确保 chapter 始终有可用名称 fallback
        if (q.chapter_id) {
          chapterSet.add(q.chapter_id);
          if (q.chapter_name && !chapterMap.has(q.chapter_id)) {
            chapterMap.set(q.chapter_id, q.chapter_name);
          }
        }
      });
      
      const chapterList = Array.from(chapterSet)
        .sort((a, b) => parseInt(a) - parseInt(b))
        .map(id => {
          // 如果原数据返回了 chapter_name，可以通过映射表读取，本处通过固定模板生成兜底
          return { id: String(id), name: chapterMap.get(id) || `第 ${id} 章` };
        });

      this.setData({
        allQuestions: processedData,
        chapters: [{ id: CONSTANTS.FILTER_ALL, name: '全部章节' }, ...chapterList],
        isLoading: false
      });
      
      this.filterData();
    } catch (error) {
      console.error('[Explorer] 加载失败:', error);
      wx.showToast({ title: error.message || '获取题库失败', icon: 'none' });
      this.setData({ isLoading: false, allQuestions: [], filteredQuestions: [], noResult: true });
    } finally {
      clearTimeout(loadingTimer);
      wx.hideLoading();
    }
  },

  async onPullDownRefresh() {
    await this.loadData();
    wx.stopPullDownRefresh(); // 停止下拉刷新
  },

  onUnload() {
    // 统一清理防抖定时器等，防避内存泄漏
    if (this.searchTimeout) {
      clearTimeout(this.searchTimeout);
      this.searchTimeout = null;
    }
  },

  onChapterChange(e) {
    this.setData({ chapterIndex: e.detail.value });
    this.filterData();
  },

  onStatusChange(e) {
    this.setData({ statusIndex: e.detail.value });
    this.filterData();
  },

  // C-P1-9: 难度筛选变更
  onDifficultyChange(e) {
    this.setData({ difficultyIndex: e.detail.value });
    this.filterData();
  },

  onSearchInput(e) {
    this.setData({ searchQuery: e.detail.value });
    // 防抖处理实时搜索，避免频繁触发 filterData 和重渲染
    if (this.searchTimeout) {
      clearTimeout(this.searchTimeout);
    }
    this.searchTimeout = setTimeout(() => {
      this.filterData();
    }, 300); // 300ms 延迟
  },

  onSearchConfirm(e) {
    if (this.searchTimeout) {
      clearTimeout(this.searchTimeout);
    }
    this.filterData();
  },

  clearSearch() {
    this.setData({ searchQuery: '' });
    if (this.searchTimeout) {
      clearTimeout(this.searchTimeout);
    }
    this.filterData();
  },

  filterData() {
    const selectedChapter = this.data.chapters[this.data.chapterIndex].id;
    const selectedStatus = this.data.statuses[this.data.statusIndex].id;
    const selectedDifficulty = this.data.difficulties[this.data.difficultyIndex].id; // C-P1-9
    const query = this.data.searchQuery.trim().toLowerCase();
    
    // 增加基于查询条件的缓存策略以复用先前的过滤结果，提高性能
    const filterKey = `${selectedChapter}_${selectedStatus}_${selectedDifficulty}_${query}`;
    if (this.filterCache && this.filterCache.key === filterKey) {
      this.setData({
        filteredQuestions: this.filterCache.result,
        noResult: this.filterCache.result.length === 0
      });
      return;
    }

    let result = this.data.allQuestions;
    
    if (query) {
      result = result.filter(q => q.content.toLowerCase().includes(query));
    }
    
    if (selectedChapter !== CONSTANTS.FILTER_ALL) {
      // 增加 String 强绑容错，防备数据源 id 为数字类型报错拦截
      result = result.filter(q => String(q.chapter_id) === String(selectedChapter));
    }
    
    if (selectedStatus !== CONSTANTS.FILTER_ALL) {
      result = result.filter(q => q.status === selectedStatus);
    }

    // C-P1-9: 难度筛选
    if (selectedDifficulty !== CONSTANTS.FILTER_ALL) {
      result = result.filter(q => String(q.difficulty) === selectedDifficulty);
    }
    
    // 设置缓存便于复用
    this.filterCache = { key: filterKey, result };

    this.setData({ 
      filteredQuestions: result,
      noResult: result.length === 0
    });
  },

  goToDetail(e) {
    const questionId = e.currentTarget.dataset.id;
    // P1-7: 修复跳转目标页为刷题页的浏览模式（原 /pages/detail/detail 不存在）
    wx.navigateTo({
      url: `/pages/study/study?mode=browse&id=${questionId}`
    });
  }
});