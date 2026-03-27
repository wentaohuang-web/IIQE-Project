const app = getApp()
const dataLoader = require('../../utils/dataLoader.js');
const { get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关，禁止各页面独立声明
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const getAssetBaseUrl = () => {
  const { baseUrl = '' } = app.globalData || {};
  return baseUrl.replace(/\/api\/?$/, '');
};

const fixPath = (path) => {
  if (!path) return '';
  if (/^https?:\/\//.test(path)) return path;
  if (path.startsWith('/images/')) return path;
  if (path.startsWith('images/')) return `/${path}`;
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${getAssetBaseUrl()}${normalizedPath}`;
};

const decodeQueryValue = (value = '') => {
  if (!value) return '';
  try {
    return decodeURIComponent(value);
  } catch (error) {
    return value;
  }
};

const DEFAULT_COURSE_THUMBNAIL = '/images/empty.png';

const normalizeSubjectCode = (subjectCode = '') => {
  return String(subjectCode || '').trim().toLowerCase();
};

const getCurrentCourseId = () => {
  return app.globalData.currentCourseId || wx.getStorageSync('currentCourseId') || '';
};

const getCurrentSubjectCode = () => {
  return normalizeSubjectCode(app.globalData.currentSubjectCode || wx.getStorageSync('currentSubjectCode') || '');
};

const syncCurrentSubjectContext = ({ courseId = '', subjectCode = '' }) => {
  const normalizedSubjectCode = normalizeSubjectCode(subjectCode);

  if (courseId) {
    app.globalData.currentCourseId = courseId;
    wx.setStorageSync('currentCourseId', courseId);
  }

  if (normalizedSubjectCode) {
    app.globalData.currentSubjectCode = normalizedSubjectCode;
    wx.setStorageSync('currentSubjectCode', normalizedSubjectCode);
  }
};

// 临时演示用的 MOCK 数据（待后端接口完成后移除此数据和 processDashboardData 逻辑）
const MOCK_DASHBOARD_DATA = {
  subject: {
    name: "IIQE 卷一",
    coverImage: "https://yuyukid.com/iiqe/images/P1.webp",
    syllabusUrl: "https://yuyukid.com/iiqe/pdf/p1_scope.pdf",
    textbookUrl: "https://yuyukid.com/iiqe/pdf/p1_bible.pdf",
    notesUrl: "https://yuyukid.com/iiqe/pdf/p1_notes.pdf"
  },
  study: {
    masteredCount: 300,
    totalCount: 1000,
    examDate: '2026-02-01' // 如果留空null则强制触发弹窗，如果有值如 '2026-04-01' 则走正常拦截
  },
  plan: {
    dueCount: 45,
    newCount: 200
  },
  prediction: {
    score: 68,
    status: "red", // red, orange, green
    advice: "未通过！距离及格还差 2 分，重点突击第三章！"
  }
};

Page({
  data: {
    // 导航栏高度适配
    statusBarHeight: app.globalData.statusBarHeight,
    navContentHeight: app.globalData.navContentHeight,
    navBarHeight: app.globalData.navBarHeight,

    // 课程卡片初始骨架数据 (实际数据将在 onLoad 时由接口或 Mock 注入)
    course: {
      id: '',
      subjectCode: '',
      title: "加载中...", // 课程标题
      thumbnail: DEFAULT_COURSE_THUMBNAIL, // 课程封面图
      progress: 0, // 当前进度
      total: 0, // 总题量
      daysLeft: null // 剩余天数
    },
    
    // 预测分初始骨架数据
    prediction: {
      score: 0,
      status: '', // 初始改为空，在无数据时做条件渲染
      message: '正在评估您的预测分...'
    },

    // 日常计划初始骨架数据
    dailyPlan: {
      dueCount: 0, // 待复习数量
      newCount: 0 // 新题配额
    },

    // 功能宫格数据 (将从配置加载)
    features: [],

    // 备考资料数据 (将从配置加载)
    resources: [],

    // 动态文本配置
    texts: {},
    calendarTexts: {},
    defaultCourseThumbnail: DEFAULT_COURSE_THUMBNAIL,

    // 考期日历数据
    showExamModal: false,
    calendarMode: 'view', // 'view' | 'edit'
    examDataMap: {},
    currentYear: 2026,
    currentMonth: 3,
    calendarDays: [],
    selectedDate: '',
    selectedSlots: null,
    isLoginModalShow: false,
    isRegisterModalShow: false,
    modalConfig: {}, // 弹窗UI配置文字

    // 滑动切换月份
    touchStartX: 0,
    touchStartY: 0
  },

  /**
   * 生命周期函数--监听页面加载
   */
  async onLoad(options) {
    const safeOptions = options || {};

    // 初始化校验标记
    this._isUserStatusChecked = false;

    // 页面加载时的逻辑
    if (safeOptions.code) {
      console.log('接收到科目编码:', safeOptions.code);
      // P0-1: 将科目ID存入全局状态，供所有子页面 API 调用统一读取
      const selectedSubjectId = safeOptions.id || safeOptions.courseId || safeOptions.code || '';
      const selectedSubjectCode = normalizeSubjectCode(safeOptions.code);
      syncCurrentSubjectContext({ courseId: selectedSubjectId, subjectCode: selectedSubjectCode });

      this.setData({
        'course.id': selectedSubjectId,
        'course.subjectCode': selectedSubjectCode,
      });
      
      if (safeOptions.title) {
         // 接收标题并更新
         this.setData({ 'course.title': decodeQueryValue(safeOptions.title) });
      }

      if (safeOptions.imgUrl) {
        this.setData({ 'course.thumbnail': fixPath(decodeQueryValue(safeOptions.imgUrl)) });
      }
    }

    // C20: 使用动态科目编码，不再硬编码 'p1'
    const subjectCode = normalizeSubjectCode(safeOptions.code || getCurrentSubjectCode() || 'p1');

    // 1. 获取核心面板/学习数据
    await this.initDashboardData(subjectCode, getCurrentCourseId() || safeOptions.id || safeOptions.courseId || '');

    // 2. 加载考期数据
    this.loadExamData().then(() => {
      // 考期数据加载完毕后，进行状态与考期校验
      this.checkUserStatus();
      this._isUserStatusChecked = true;
    });
  },

  /**
   * 模拟从后台聚合接口抓取用户针对本课程的学习流水、计划与预测分
   * 聚合面板接口: GET /study/dashboard?subjectCode=p1
   */
  async initDashboardData(subjectCode, courseId = '') {
    this.setData({ isLoading: true, errorMsg: '' });
    try {
      // 使用 Promise.all 并行加载系统配置与课程配置，加统一 catch 兜底
      await Promise.all([
        dataLoader.loadConfig('system').then(res => {
           if (res && res.common && res.common.modals) {
               this.setData({ modalConfig: res.common.modals });
           }
        }),
        dataLoader.loadConfig('course').then(res => {
          if (res) {
            const updates = {};
            if (res.features) updates.features = res.features;
            if (res.resources) updates.resources = res.resources;
            if (res.texts) updates.texts = res.texts;
            if (res.calendarTexts) updates.calendarTexts = res.calendarTexts;
            this.setData(updates);
          }
        })
      ]).catch(err => {
         console.error('[CoursePage][Config] 的全局并发配置加载出现部分失败', err);
         wx.showToast({ title: '部分配置加载失败', icon: 'none' });
      });

      // 获取仪表盘数据
      let dashboardData = null;
      if (app.globalData.isProduction) {
        // 调用真实的生产环境接口
        try {
          // request.js 在 code=200 时直接 resolve(data), 所以 res 本身就是 data 字段
          const res = await get(api.STUDY_DASHBOARD, { subjectCode, courseId });
          if (res) {
            dashboardData = res;
          } else {
            throw new Error('获取学习数据失败');
          }
        } catch (apiErr) {
          console.error('[CoursePage][API] 获取 dashboard 失败:', apiErr);
          throw apiErr;
        }
      } else {
        // 临时 MOCK_DASHBOARD_DATA
        console.warn('⚠️ [CoursePage] 当前运行在 Mock 模式，使用本地兜底数据');
        dashboardData = MOCK_DASHBOARD_DATA;
      }

      if (dashboardData) {
        this.processDashboardData(dashboardData);
      }
    } catch (err) {
      console.error('[CoursePage][Init] 初始化面板数据失败', err);
    }
  },

  /**
   * 前后端字段映射转译器 (适配既有 WXML 模板)
   */
  processDashboardData(data) {
    if (!data) return;

    const hasPresetTitle = this.data.course.title && this.data.course.title !== '加载中...';
    const presetThumbnail = fixPath(this.data.course.thumbnail);
    const resolvedCourseId = this.data.course.id || data.subject?.id || getCurrentCourseId();
    const resolvedSubjectCode = normalizeSubjectCode(this.data.course.subjectCode || data.subject?.code || getCurrentSubjectCode());

    syncCurrentSubjectContext({ courseId: resolvedCourseId, subjectCode: resolvedSubjectCode });

    // 解析出需要的天数差计算 (距离考试还有多少天)
    let daysLeft = null;
    if (data.study && data.study.examDate) {
       const dateArr = data.study.examDate.split('-');
       // 增加日期边界判断
       if (dateArr.length === 3) {
         const [y, m, d] = dateArr.map(Number);
         if (!isNaN(y) && !isNaN(m) && !isNaN(d)) {
           const examDateObj = new Date(y, m - 1, d);
           if (examDateObj.toString() !== 'Invalid Date') {
             const today = new Date();
             today.setHours(0, 0, 0, 0);
             examDateObj.setHours(0, 0, 0, 0);
             daysLeft = Math.ceil((examDateObj - today) / (1000 * 60 * 60 * 24));
           }
         }
       }
    }

    this.setData({
      'course.id': resolvedCourseId,
      'course.subjectCode': resolvedSubjectCode,
      'course.title': hasPresetTitle ? this.data.course.title : (data.subject?.name || this.data.course.title),
      'course.thumbnail': presetThumbnail || fixPath(data.subject?.coverImage || data.subject?.coverUrl || '') || DEFAULT_COURSE_THUMBNAIL,
      'course.progress': data.study?.masteredCount || 0,
      'course.total': data.study?.totalCount || 1000,
      'course.examDate': data.study?.examDate || null, // 显式记录是否选择了考期排查用
      'course.daysLeft': daysLeft, // 覆盖为真实天数，如果为空/null则会触发日历拦截
      'course.syllabusUrl': data.subject?.syllabusUrl || '',
      'course.textbookUrl': data.subject?.textbookUrl || '',
      'course.notesUrl': data.subject?.notesUrl || '',
      
      'dailyPlan.dueCount': data.plan?.dueCount || 0,
      'dailyPlan.newCount': data.plan?.newCount || 0,
      
      'prediction.score': data.prediction?.score || 0,
      'prediction.status': data.prediction?.status || 'red',
      'prediction.message': data.prediction?.advice || '暂无预测分，请多刷题'
    });
  },

  onCourseThumbnailError() {
    if (this.data.course.thumbnail === DEFAULT_COURSE_THUMBNAIL) {
      return;
    }

    console.warn('[CoursePage] 课程封面加载失败，切换为默认占位图');
    this.setData({
      'course.thumbnail': DEFAULT_COURSE_THUMBNAIL
    });
  },

  async loadExamData() {
    const subjectCode = normalizeSubjectCode(this.data.course.subjectCode || getCurrentSubjectCode() || 'p1');

    // 调用新封装的获取考期数据接口
    const res = await dataLoader.getExamDates(subjectCode);

    if (res) {
      const map = {};
      
      const process = (type, list) => {
        list.forEach(item => {
          if (!map[item.date]) map[item.date] = { computer: [], written: [] };
          map[item.date][type] = item.slots;
        });
      };
      // 注意: res 此时已经是当前科目下的数据，而不是全量了
      if (res.computer_exam) process('computer', res.computer_exam);
      if (res.written_exam) process('written', res.written_exam);
      this._calendarCache = {}; // 数据更新时清空日历缓存
      this.setData({ examDataMap: map });
    } else {
      console.log('未找到该课程的考试时间数据:', subjectCode);
      this._calendarCache = {}; // 分支防脏
      this.setData({ examDataMap: {} });
    }
  },

  /**
   * 导航栏返回按钮点击
   */
  onBack() {
    wx.navigateBack({
      delta: 1,
      fail: () => {
        // 如果无法返回（例如是分享卡片进来的），则跳转到首页
        wx.switchTab({
          url: '/pages/index/index',
        });
      }
    });
  },

  /**
   * 生命周期函数--监听页面显示
   */
  onShow() {
    // 每次显示页面时，仅在未完成考期校验时执行校验，避免频繁切页重复执行
    if (!this._isUserStatusChecked && this.data.examDataMap && Object.keys(this.data.examDataMap).length > 0) {
      this.checkUserStatus(false);
      this._isUserStatusChecked = true;
    }
  },

  // --- 鉴权与前置校验逻辑 ---
  
  checkUserStatus(requireExamDate = true) {
    const token = wx.getStorageSync('token'); 
    
    if (!token) {
      console.log(' [Auth Check] 用户未登录 (Token不存在) -> 准备拉起登录弹窗');
      // 未登录，直接通过修改 properties/data 来控制弹窗显示
      // 检查当前页面是否已经定义了相关数据状态以渲染对应组件
      this.setData({
        isLoginModalShow: true
      });
      return false;
    }

    if (requireExamDate) {
      console.log(' [Auth Check] 用户已登录 (Token有效) -> 进入考期校验流');
      // 已登录，放行后校验考试日期，若未通过则拦截后续操作
      return this.checkExamDateEnforcement();
    }

    return true;
  },

  checkExamDateEnforcement() {
    const examDate = this.data.course.examDate; 
    const daysLeft = this.data.course.daysLeft;

    console.log(' [Date Check] 当前考期状态:', { examDate, daysLeft });

    // 如果考期为空(没有设置) 或者 已过期 (<0)，强制弹窗
    if (!examDate || daysLeft === undefined || daysLeft === null || daysLeft < 0) {
      console.warn(' [Date Check] 考期校验未通过: 强制拦截');
      
      // C19: 如果已过期，保留 daysLeft < 0 状态以维持顶部横幅展示
      // 不再清除 examDate，让 retake-banner 持续可见引导用户开启新一轮备考

      if (!this.data.showExamModal) { 
        wx.showModal({
          title: (!examDate || daysLeft === null) ? '请设置考试日期' : '考试已过期',
          content: '设定最新考试日期后，系统将为您开启/更新智能复习规划',
          showCancel: false,
          success: () => {
             this.onTapEditCourse();
          }
        });
      }
      return false;
    }
    this._isUserStatusChecked = true;
    return true;
  },
  
  onLoginSuccess() {
    this.checkUserStatus(false); 
  },
  
  onLoginCancel() {
    console.log(' [Auth] 用户取消登录，返回首页');
    wx.switchTab({
      url: '/pages/index/index',
    });
  },

  showRegister() {
    this.setData({
      isLoginModalShow: false,
      isRegisterModalShow: true
    });
  },

  onRegisterSuccess() {
    this.checkUserStatus(false);
  },

  showLogin() {
    this.setData({
      isRegisterModalShow: false,
      isLoginModalShow: true
    });
  },

  // --- 事件处理函数 ---

  // 二战重置周期
  onResetCourse() {
    wx.showModal({
      title: '重新备考',
      content: '开启新一轮备考将结束您当前的统计周期，保留复仇者错题基因。确认重置吗？',
      success: (res) => {
        if (res.confirm) {
          wx.showLoading({ title: '重置中...' });
          
          const courseId = getCurrentCourseId() || this.data.course.id || '';
          
          if (app.globalData.isProduction) {
            // P0-4: 接入真实后端 API，触发设计书 §3.5 规定的事务操作
            post(api.EXAM_RESET, { courseId }).then(() => {
              wx.hideLoading();
              wx.showToast({ title: '重置成功', icon: 'success' });
              
              // 清除本地缓存 (scope/queue/review_pool 等)
              const userInfo = wx.getStorageSync('userInfo') || {};
              const uid = userInfo.id || 'guest';
              // 清除刷题队列缓存
              ['mix', 'mistake', 'favorite', 'browse'].forEach(mode => {
                wx.removeStorageSync(`current_study_queue_${uid}_${mode}`);
                wx.removeStorageSync(`current_study_index_${uid}_${mode}`);
              });
              // 清除重试队列
              wx.removeStorageSync(`study_retry_queue_${uid}`);
              
              // 更新本地数据，并唤起考期选择
              this.setData({
                'course.examDate': null,
                'course.daysLeft': null, 
                'course.progress': 0,
                'prediction.score': 0,
                'prediction.status': 'green',
                'prediction.message': '正在评估您的预测分...',
                'dailyPlan.dueCount': 0,
                'dailyPlan.newCount': 0
              });
              this.onTapEditCourse(); // 唤起考期选择
            }).catch(err => {
              wx.hideLoading();
              console.error('[CoursePage] 重置失败:', err);
              wx.showToast({ title: '重置失败，请稍后重试', icon: 'none' });
            });
          } else {
            // 测试环境下使用模拟延迟
            setTimeout(() => {
              wx.hideLoading();
              wx.showToast({ title: '重置成功', icon: 'success' });
              this.setData({
                'course.examDate': null,
                'course.daysLeft': null, 
                'course.progress': 0,
                'prediction.score': 0,
                'prediction.status': 'green',
                'prediction.message': '正在评估您的预测分...',
                'dailyPlan.dueCount': 0,
                'dailyPlan.newCount': 0
              });
              this.onTapEditCourse(); // 唤起考期选择
            }, 1000);
          }
        }
      }
    });
  },

  // 点击修改课程
  onTapEditCourse() {
    // 设置当前年月
    const now = new Date();
    const year = now.getFullYear();
    const month = now.getMonth() + 1;
    
    this.setData({ 
      showExamModal: true,
      calendarMode: 'edit',
      selectedDate: '', // 编辑模式初始不选中
      selectedSlots: null,
      selectedExamType: ''
    });
    this.generateCalendar(year, month, '');
  },

  // 开始刷题
  startStudy() {
    if (!this.checkUserStatus(true)) return; // 只有智能刷题强制校验考期
    wx.navigateTo({
      url: '/pages/study/study?mode=mix' 
    })
  },

  // 全真模考
  goToMockExam() {
    if (!this.checkUserStatus(false)) return; // 无需强制检查考期
    wx.navigateTo({
      url: '/pages/exam/exam' 
    })
  },

  // 错题本
  goToMistakes() {
    if (!this.checkUserStatus(false)) return; // 无需强制检查考期
    wx.navigateTo({
      url: '/pages/mistakes/mistakes' 
    })
  },

  // 收藏夹
  goToFavorites() {
    if (!this.checkUserStatus(false)) return; // 无需强制检查考期
    wx.navigateTo({
      url: '/pages/favorites/favorites' 
    })
  },

  // 题库浏览
  goToExplorer() {
    if (!this.checkUserStatus(false)) return; // 无需强制检查考期
    wx.navigateTo({
      url: '/pages/explorer/explorer' 
    })
  },

  // 动态处理功能宫格点击
  onTapFeature(e) {
    const action = e.currentTarget.dataset.action;
    if (action && typeof this[action] === 'function') {
      this[action]();
    } else {
      wx.showToast({ title: `功能未配置: ${action || '未知'}`, icon: 'none' });
    }
  },

  // --- 新增：备考资料与工具通用事件 ---

  // 封装统一的 PDF 打开处理方法
  openPdf(url, emptyTip) {
    if (!url) {
      wx.showToast({ title: emptyTip, icon: 'none' });
      return;
    }
    if (!url.toLowerCase().endsWith('.pdf')) {
      wx.showToast({ title: '非PDF文件格式，无法预览', icon: 'none' });
      return;
    }
    this.downloadAndOpenDoc(url);
  },

  // 打开考试范围 PDF
  openSyllabus() {
    this.openPdf(this.data.course.syllabusUrl, '暂未提供考试范围');
  },

  // 打开官方教材 PDF
  openTextbook() {
    this.openPdf(this.data.course.textbookUrl, '暂未提供教材');
  },

  // 打开课程讲义 PDF
  openNotes() {
    this.openPdf(this.data.course.notesUrl, '暂未提供讲义');
  },

  // 通用下载并预览文档工具
  downloadAndOpenDoc(url) {
    wx.showLoading({ title: '加载中...' });
    wx.downloadFile({
      url: url,
      success: function (res) {
        if (res.statusCode === 200) {
          const filePath = res.tempFilePath;
          wx.openDocument({
            filePath: filePath,
            success: function (res) {
              console.log('打开文档成功');
            },
            fail: function() {
              wx.showToast({ title: '无法打开此类型文件', icon: 'none' });
            }
          });
        } else {
          wx.showToast({ title: '文件获取失败', icon: 'none' });
        }
      },
      fail: (err) => {
        console.error("下载失败", err);
        wx.showToast({ title: '下载失败', icon: 'none' });
      },
      complete: () => {
        wx.hideLoading();
      }
    });
  },

  // 查询最新考试时间
  checkExamDate() {
    const dates = Object.keys(this.data.examDataMap).sort();
    let year = new Date().getFullYear();
    let month = new Date().getMonth() + 1;
    let selectedDate = '';

    if (dates.length > 0) {
      // 默认选中第一个有考试的日期
      const firstDate = new Date(dates[0]);
      year = firstDate.getFullYear();
      month = firstDate.getMonth() + 1;
      selectedDate = dates[0];
    }

    this.setData({ 
      showExamModal: true,
      calendarMode: 'view' 
    });
    this.generateCalendar(year, month, selectedDate);
  },

  closeExamModal() {
    this.setData({ showExamModal: false });
  },

  // 确认修改考试日期
  confirmExamDate() {
    if (!this.data.selectedDate) {
      wx.showToast({ title: '请选择日期', icon: 'none' });
      return;
    }

    const [y, m, d] = this.data.selectedDate.split('-').map(Number);
    const newDate = new Date(y, m - 1, d);
    
    // Normalize time to compare dates only
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    newDate.setHours(0, 0, 0, 0);

    const diffTime = newDate - today;
    const diffDays = Math.ceil(diffTime / (1000 * 60 * 60 * 24));

    if (diffDays < 0) {
      wx.showToast({ title: '考期不能早于今天', icon: 'none' });
      return;
    }

    // Update course data (本地先更新, 确保 UI 即时响应)
    this.setData({
      'course.examDate': this.data.selectedDate,
      'course.daysLeft': diffDays,
      showExamModal: false
    });

    // C-P0-4 修复: 同步考试日期到后端, 确保 daysLeft 在间隔重复算法中可用
    if (app.globalData.isProduction) {
      const courseId = getCurrentCourseId();
      post(api.LEARN_SETEXAMDATE, {
        courseId: courseId,
        subjectCode: getCurrentSubjectCode(),
        examDate: this.data.selectedDate
      }).then(() => {
        console.log('[Production] 考试日期已同步后端:', this.data.selectedDate);
      }).catch(err => {
        console.error('[Production] 考试日期同步失败:', err);
        // 失败时仍保留本地值, 下次进入页面重试
      });
    }

    // 同步到本地缓存, 防止页面切换丢失
    wx.setStorageSync('examDate', this.data.selectedDate);
    app.globalData.examDate = this.data.selectedDate;

    wx.showToast({ title: '考期已更新', icon: 'success' });
  },

  generateCalendar(year, month, selectedDate) {
    if (!this._calendarCache) this._calendarCache = {};
    const cacheKey = `${year}-${month}`;
    let days = this._calendarCache[cacheKey];

    if (!days) {
      const firstDay = new Date(year, month - 1, 1).getDay();
      const daysInMonth = new Date(year, month, 0).getDate();
      days = [];

      for (let i = 0; i < firstDay; i++) {
        days.push({ empty: true });
      }

      for (let i = 1; i <= daysInMonth; i++) {
        const m = month < 10 ? '0' + month : month;
        const d = i < 10 ? '0' + i : i;
        const dateStr = `${year}-${m}-${d}`;
        const examData = this.data.examDataMap[dateStr];
        
        let examType = '';
        if (examData) {
          const hasComputer = examData.computer && examData.computer.length > 0;
          const hasWritten = examData.written && examData.written.length > 0;
          if (hasComputer && hasWritten) examType = 'both';
          else if (hasComputer) examType = 'computer';
          else if (hasWritten) examType = 'written';
        }

        days.push({
          empty: false,
          day: i,
          date: dateStr,
          hasExam: !!examData,
          examType: examType
        });
      }
      this._calendarCache[cacheKey] = days; // 将当月日历数组存入浅缓存
    }

    let selectedType = '';
    if (selectedDate && this.data.examDataMap[selectedDate]) {
      const data = this.data.examDataMap[selectedDate];
      if (data.computer && data.computer.length > 0 && data.written && data.written.length > 0) {
        selectedType = 'both';
      } else if (data.written && data.written.length > 0) {
        selectedType = 'written';
      } else if (data.computer && data.computer.length > 0) {
        selectedType = 'computer';
      }
    }

    this.setData({
      currentYear: year,
      currentMonth: month,
      calendarDays: days,
      selectedDate: selectedDate || '',
      selectedSlots: selectedDate ? this.data.examDataMap[selectedDate] : null
    });
  },

  prevMonth() {
    let { currentYear, currentMonth } = this.data;
    currentMonth--;
    if (currentMonth < 1) {
      currentMonth = 12;
      currentYear--;
    }
    this.generateCalendar(currentYear, currentMonth, '');
  },

  nextMonth() {
    let { currentYear, currentMonth } = this.data;
    currentMonth++;
    if (currentMonth > 12) {
      currentMonth = 1;
      currentYear++;
    }
    this.generateCalendar(currentYear, currentMonth, '');
  },

  selectDate(e) {
    const date = e.currentTarget.dataset.date;
    const type = e.currentTarget.dataset.type;
    
    if (!date) return;
    
    this.setData({
      selectedDate: date,
      selectedSlots: this.data.examDataMap[date] || null
    });
  },

  onTouchStart(e) {
    this.setData({
      touchStartX: e.touches[0].pageX,
      touchStartY: e.touches[0].pageY
    });
  },

  onTouchEnd(e) {
    const touchEndX = e.changedTouches[0].pageX;
    const touchEndY = e.changedTouches[0].pageY;
    const dx = touchEndX - this.data.touchStartX;
    const dy = touchEndY - this.data.touchStartY;

    // 识别为水平滑动：X 轴偏移大于 50，且 Y 轴偏移小于 80（防止斜滑误触）
    if (Math.abs(dx) > 50 && Math.abs(dy) < 80) {
      if (dx > 0) {
        this.prevMonth();
      } else {
        this.nextMonth();
      }
    }
  },

  // 阻止事件冒泡空实现(被wxml中的catchtap使用，请勿删除)
  stopProgation() {}
})
