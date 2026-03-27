App({
  
  onLaunch: function () {
    const token = wx.getStorageSync('token');
    if (token) {
      this.globalData.token = token;
      this.globalData.isLogin = true;
    }

    const systemInfo = wx.getSystemInfoSync();
    const menuButtonInfo = wx.getMenuButtonBoundingClientRect();

    // 状态栏高度
    this.globalData.statusBarHeight = systemInfo.statusBarHeight;
    // 胶囊按钮（右上角菜单）位置信息
    this.globalData.menuButtonInfo = menuButtonInfo;

    // 计算导航栏高度
    this.globalData.navContentHeight = (menuButtonInfo.top - systemInfo.statusBarHeight) * 2 + menuButtonInfo.height;
    this.globalData.navBarHeight = systemInfo.statusBarHeight + this.globalData.navContentHeight;

    // 网络状态监听：触发本地答题重试队列合并补偿同步
    wx.onNetworkStatusChange((res) => {
      if (res.isConnected) {
        this.flushRetryQueue();
      }
    });
    // 启动时也检测一次
    wx.getNetworkType({
      success: (res) => {
        if (res.networkType !== 'none') this.flushRetryQueue();
      }
    });
  },

  // P0-7: 补偿同步本地遗留的答题记录
  // 修复: key 必须与 study.js getRetryCacheKey() 保持一致 = `study_retry_queue_{uid}`
  flushRetryQueue() {
    const { getStudyRetryCacheKey, replayGlobalRetryQueue } = require('./utils/retryQueue.js');
    const userInfo = wx.getStorageSync('userInfo') || {};
    const key = getStudyRetryCacheKey(userInfo);
    let retryQueue = wx.getStorageSync(key) || [];
    if (retryQueue.length > 0) {
      console.log('网络恢复，正在合并同步遗留的答题记录...', retryQueue.length, '条');
      // P1-4: 通过批量接口 /api/study/submitBatch 上传 retryQueue
      if (this.globalData.isProduction) {
        const { post } = require('./utils/request.js');
        const api = require('./api.js');
        post(api.EXAM_STUDY_SUBMIT_BATCH, retryQueue, { showLoading: false }).then(() => {
          wx.removeStorageSync(key);
          console.log('遗留记录同步完毕');
        }).catch(err => {
          console.warn('批量补偿上传失败, 等待下次重试', err);
        });
      } else {
        // 测试环境直接清除
        wx.removeStorageSync(key);
        console.log('遗留记录同步完毕 (测试环境)');
      }
    }

    // C-P1-1: 处理 request.js 全局离线重试队列
    const globalRetryQueue = wx.getStorageSync('retryQueue') || [];
    if (globalRetryQueue.length > 0 && this.globalData.isProduction) {
      console.log('网络恢复，正在处理全局重试队列...', globalRetryQueue.length, '条');
      const { request } = require('./utils/request.js');
      replayGlobalRetryQueue(globalRetryQueue, request).then((remaining) => {
        wx.setStorageSync('retryQueue', remaining);
        if (remaining.length === 0) wx.removeStorageSync('retryQueue');
        console.log('全局重试队列处理完毕, 失败', remaining.length, '条');
      });
    }
  },

  globalData: {
    statusBarHeight: 0,
    navBarHeight: 0,
    navContentHeight: 0,
    menuButtonInfo: null,
    // baseUrl: 'https://api.yuyukid.com/api', 
    baseUrl: 'https://test.yuyukid.com/api', 
    // baseUrl: 'http://127.0.0.1:8080/api',
    token: '', // 用户登录token
    isLogin: false, // 是否登录
    isLoginModalShow: false, // 登录弹窗是否显示
    isUpgradeModalShow: false, // 升级弹窗是否显示
    isAuthModalShow: false, // 授权弹窗是否显示

    // ============================================================
    // P0-2: 全局生产环境开关 (统一管控)
    // 所有页面通过 app.globalData.isProduction 读取，禁止各页面自行声明
    // C-P0-1 修复: 已切换为 true, 答题结果正常上报后端
    // ============================================================
    isProduction: true, // true: 生产环境，false: 测试环境（默认）
    enableMockReportData: false,
    appId:'wx852b87cac2c02b15',
    // ============================================================
    // P0-1: 当前选中的科目ID (courseId / subjectCode)
    // 由 index 页选择课程时写入，所有 API 调用统一读取
    // ============================================================
    currentCourseId: '',   // 科目ID，如 '1' 或 UUID
    currentSubjectCode: '' // 科目编码，如 'p1'
  }
})
