const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const { get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const CONSTANTS = {
  API_URL: api.EXAM_FAVORITES_LIST,
  API_TOGGLE_URL: api.EXAM_FAVORITES_TOGGLE,
  PAGE_SIZE: 50, // 调整为更通用的分页/拉取量常量
  TAB_TYPES: {
    TIME: 'time',
    CHAPTER: 'chapter'
  },
  LOADING_TIMEOUT: 10000 // 10秒超时防御
};

Page({
  data: {
    favorites: [],
    totalFavorites: 0,
    currentTab: 'time', // 'time' 或 'chapter'
    isEmpty: false, // 控制空状态占位符，避免列表未加载完时闪烁
    page: 1, // 当前分页页码
    hasMore: true, // 是否还有更多数据
    isLoading: false, // 防止重复触发加载
    isLoginModalShow: false // 登录弹窗开关
  },

  onLoad() {
    // 1. 登录验证防线：收藏夹必须强依赖用户身份
    if (!app.globalData.isLogin) {
      wx.showToast({
        title: '请先登录',
        icon: 'none',
        duration: 2000
      });
      // 唤起登录弹窗，而非直接退回
      this.setData({ isLoginModalShow: true });
      return;
    }

    this.loadFavorites();
  },

  onUnload() {
    // 防御：页面销毁时清理定时器，避免内存泄漏
    if (this.loadingTimer) clearTimeout(this.loadingTimer);
  },

  onShow() {
    // 每次进入页面重新刷新第一页（覆盖模式），确保数据最新
    // 增加刷新防抖，避免详情页快速返回导致的频繁无用刷新
    const now = Date.now();
    if (this._lastRefreshTime && (now - this._lastRefreshTime < 1000)) {
      return;
    }
    this._lastRefreshTime = now;
    this.refreshFavorites(); 
  },

  onPullDownRefresh() {
    this.refreshFavorites().then(() => {
      wx.stopPullDownRefresh();
    });
  },

  onReachBottom() {
    if (this.data.hasMore && !this.data.isLoading) {
      this.loadMoreFavorites();
    }
  },

  // 重新加载（第一页）
  async refreshFavorites() {
    this.setData({ 
      page: 1, 
      hasMore: true, 
      favorites: [] // 可选：清空以重新加载，或保留旧数据平滑过渡
    });
    await this.loadFavorites(1, true);
  },

  // 加载更多（下一页）
  async loadMoreFavorites() {
    const nextPage = this.data.page + 1;
    await this.loadFavorites(nextPage, false);
  },

  /**
   * 加载收藏列表
   * @param {number} page 页码
   * @param {boolean} isRefresh 是否为刷新/首屏加载（为 true 时覆盖，false 时追加）
   */
  async loadFavorites(page, isRefresh) {
    if (this.data.isLoading) return;
    
    this.setData({ isLoading: true });
    if (isRefresh) {
      wx.showLoading({ title: '加载中...', mask: true });
    }

    // 增加超时处理防 loading 假死，提升用户体验，转绑到实例以备卸载
    if (this.loadingTimer) clearTimeout(this.loadingTimer);
    this.loadingTimer = setTimeout(() => {
      if (isRefresh) wx.hideLoading();
      this.setData({ isLoading: false });
      wx.showToast({ title: '加载超时，请检查网络', icon: 'none' });
    }, CONSTANTS.LOADING_TIMEOUT);

    try {
      let newFavorites = [];
      let total = 0;
      let hasMore = false; // Define hasMore initially

      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        try {
          const res = await get(CONSTANTS.API_URL, { 
            page: page, 
            limit: CONSTANTS.PAGE_SIZE,
            courseId: app.globalData.currentCourseId || '' // P0-1: 携带科目ID
          }, { timeout: CONSTANTS.LOADING_TIMEOUT });

          // request.js 在 code=200 时直接 resolve(data), res 即为后端 AjaxResult.data 字段
          // 但 request.js 对 rows != null 时返回 {total, rows, code}, 需兼容多种返回格式
          if (res && res.rows) {
             // 列表分页格式 (request.js 特殊处理的 rows 格式)
             newFavorites = res.rows;
             total = res.total || 0;
          } else if (Array.isArray(res)) {
             newFavorites = res;
             total = isRefresh ? newFavorites.length : (this.data.totalFavorites + newFavorites.length);
          } else if (res && res.list) {
             newFavorites = res.list;
             total = res.total || 0;
          } else if (res && typeof res === 'object') {
             // 兜底: res 本身可能是 data 的某种结构
             newFavorites = Array.isArray(res.data) ? res.data : [];
             total = res.total || newFavorites.length;
          }
        } catch (err) {
          if (err && (err.code === 401 || err.code === 403 || err.code === 404)) {
            app.globalData.isLogin = false;
            // 登录弹窗已由全局 request.js 调起，此处直接返回打断流程
            return;
          }
          throw err;
        }
      } else {
        // ========== 测试环境：使用本地 JSON 模拟数据 ==========
        // 模拟分页逻辑
        const allQuestions = (await dataLoader.loadData('quiz')) || [];
        const start = (page - 1) * CONSTANTS.PAGE_SIZE;
        const end = start + CONSTANTS.PAGE_SIZE;
        
        // 确保 mock 数据量足够测试分页
        // 在 mock 模式下，total 其实就是 allQuestions.length
        total = allQuestions.length;

        // 如果已经超出总数，给空数组
        newFavorites = (start < total) 
          ? allQuestions.slice(start, end).map((q, index) => ({
              ...q,
              favorite_time: `2026-02-${String(Math.floor(Math.random() * 28) + 1).padStart(2, '0')}`
            }))
          : [];
          
        hasMore = end < total;
      }

      // 数据洁净度防御 (过滤未配置 id 或者空数据)
      newFavorites = newFavorites.filter(q => q && q.id);

      // 无论生产或测试环境，优化分页 "无更多数据" 的判断逻辑
      if (app.globalData.isProduction) {
          if (total > 0) {
             // 方案A：如果后端返回了总条数 (精准判断)
             hasMore = (page * CONSTANTS.PAGE_SIZE) < total;
          } else {
             // 方案B：后端未返回 total 时的兜底策略
             // 1. 如果本页数据为空，肯定没了
             // 2. 如果本页数据小于分页大小，肯定没了
             // 3. 如果恰好等于分页大小，虽然可能有下一页，但暂且认为有，等到下一次加载空数组时再置为 false
             hasMore = newFavorites.length > 0 && newFavorites.length >= CONSTANTS.PAGE_SIZE;
          }
      }
      
      this.processAndSetData(newFavorites, null, isRefresh, page, hasMore, total);

    } catch (error) {
      console.error('[Favorites] 加载失败:', error);
      wx.showToast({ title: '加载失败', icon: 'none' });
    } finally {
      if (this.loadingTimer) clearTimeout(this.loadingTimer);
      if (isRefresh) wx.hideLoading();
      this.setData({ isLoading: false });
    }
  },

  processAndSetData(data, targetTab = null, isRefresh = true, currentPage = 1, hasMore = false, total = 0) {
    // 浅拷贝当前数组，避免破坏传入的数据结构中的引用对象，同时规避 JSON 深拷贝丢失 Date、正则等特殊属性的问题
    let sortedData = [...data];
    // 优先使用传入的目标 Tab，否则使用当前 State 中的 Tab
    let currentTab = targetTab || this.data.currentTab;
    let dataToUpdate = {};

    // 假设是加载更多，则之前的数据不清除，应追加；
    let finalList = isRefresh ? sortedData : [...this.data.favorites, ...sortedData];

    // 非法 tab 值兜底防御
    if (!Object.values(CONSTANTS.TAB_TYPES).includes(currentTab)) {
      currentTab = CONSTANTS.TAB_TYPES.TIME;
      dataToUpdate.currentTab = currentTab;
    }

    // 工具函数：安全把后端时间搓揉为纯数字格式，非标准格式兜底返回 0
    const toTimestamp = (dateStr) => {
      const timestamp = new Date(dateStr).getTime();
      return isNaN(timestamp) ? 0 : timestamp;
    };
    
    // 注意：如果是“加载更多”后，全列表可能需要重新根据 currentTab 一次性排序
    // 否则新追加的数据可能破坏整体有序性（比如按章节、按时间）
    // 但全量重排在大数据量下有性能损耗，若后端无法保证分页有序，则只能前端全量排。
    // 这里假设后端无法保证分页有序，前端统一排。
    if (currentTab === CONSTANTS.TAB_TYPES.TIME) {
      // 按时间倒序：增加格式化容错
      finalList.sort((a, b) => toTimestamp(b.favorite_time) - toTimestamp(a.favorite_time));
    } else {
      // 按章节排序：增加 parseInt 容错
      finalList.sort((a, b) => (parseInt(a.chapter_id) || 0) - (parseInt(b.chapter_id) || 0));
    }

    // 合并渲染层更新，减少通信开销
    dataToUpdate.favorites = finalList;
    // 使用传入的 total 更新总数，若未传入使用 current 已加载数量兜底，确保总数精准
    dataToUpdate.totalFavorites = total > 0 ? total : (isRefresh ? finalList.length : Math.max(this.data.totalFavorites, finalList.length));
    dataToUpdate.isEmpty = finalList.length === 0;
    dataToUpdate.page = currentPage;
    dataToUpdate.hasMore = hasMore;
    dataToUpdate.isLoading = false;

    // 如果传入了新的Tab且合法，也一并更新
    if (targetTab && targetTab !== this.data.currentTab) {
       dataToUpdate.currentTab = targetTab;
    }

    this.setData(dataToUpdate);
  },

  switchTab(e) {
    const tab = e.currentTarget?.dataset?.tab;
    // 重复点击与脏数据拦截
    if (!Object.values(CONSTANTS.TAB_TYPES).includes(tab) || this.data.currentTab === tab) {
      return; 
    }
    
    // 增加数据存在性校验
    if (!tab) return;

    // 不单独 setData currentTab，而是传入处理函数合并更新
    // 修复切换Tab丢失分页状态的bug：传入当前的 isRefresh=true 等于替换，但页面、分页标记、总数需要维持原样
    this.processAndSetData(this.data.favorites, tab, true, this.data.page, this.data.hasMore, this.data.totalFavorites);
  },

  goToDetail(e) {
    const id = e.currentTarget?.dataset?.id;
    
    // 视图层污染防御：增加 ID 二次有效性校验
    if (!id) {
      wx.showToast({ title: '数据异常，无法进入详情', icon: 'none' });
      return;
    }

    // 数据洁净防线：限流防 Storage 爆栈 (参照 mistakes.js 的策略截取 500 个)
    const ids = this.data.favorites.filter(q => q && q.id).map(q => q.id).slice(0, 500);
    
    // 改用异步存储，避免大数据量同步写入阻塞主线程导致页面跳转卡顿
    wx.setStorage({
      key: 'studyListIds',
      data: ids,
      success: () => {
        // 增加 encodeURIComponent 防御特殊字符打断 query 解析
        wx.navigateTo({
          url: `/pages/study/study?mode=favorite&id=${encodeURIComponent(id)}`
        });
      },
      fail: () => {
        wx.showToast({ title: '列表数据处理失败', icon: 'none' });
      }
    });
  },

  practiceQuestion(e) {
    this.goToDetail(e); // 修复冗余重复代码，指向同一逻辑
  },

  unfavorite(e) {
    const id = e.currentTarget?.dataset?.id;
    if (!id) return;

    wx.showModal({
      title: '提示',
      content: '确定要取消收藏吗？',
      success: (res) => {
        if (res.confirm) {
          const updateUI = () => {
            const newFavorites = this.data.favorites.filter(item => item.id !== id);
            this.setData({
              favorites: newFavorites,
              totalFavorites: Math.max(0, this.data.totalFavorites - 1),
              isEmpty: newFavorites.length === 0
            });
            wx.showToast({ title: '已取消收藏', icon: 'success' });
          };

          if (app.globalData.isProduction) {
            // 生产环境：等接口请求成功后再更新UI，加入加载中状态避免视觉闪烁和冲突
            wx.showLoading({ title: '处理中...', mask: true });
            post(CONSTANTS.API_TOGGLE_URL, { 
              questionId: id,
              courseId: app.globalData.currentCourseId || '' // P0-1: 携带科目ID
            }, { showLoading: false })
              .then(apiRes => {
                wx.hideLoading();
                // 适配 request.js 的返回机制：若进入 then 即代表服务器返回200状态码
                updateUI();
              })
              .catch(err => {
                wx.hideLoading();
                console.error('[Production] 取消收藏失败', err);
                wx.showToast({ title: '操作失败，请重试', icon: 'none' });
              });
          } else {
             // 非生产环境直接执行更新
             updateUI();
          }
        }
      }
    });
  },

  goBack() {
    wx.navigateBack();
  },

  // 接收登录成功事件
  onLoginSuccess() {
    this.setData({ isLoginModalShow: false });
    this.refreshFavorites(); // 重新加载数据
  },

  // 接收取消登录事件 (通常选择退回上一页，因为本页必须登录)
  onLoginCancel() {
    this.setData({ isLoginModalShow: false });
    wx.navigateBack(); 
  },

  // 供全局 request.js 调用的唤起登录弹窗方法
  showLoginModal() {
    this.setData({ isLoginModalShow: true });
  }
});