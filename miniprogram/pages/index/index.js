// pages/index/index.js
const { get } = require('../../utils/request.js');
const dataLoader = require('../../utils/dataLoader.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关，禁止各页面独立声明
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const getAssetBaseUrl = () => {
  const { baseUrl = '' } = getApp().globalData || {};
  return baseUrl.replace(/\/api\/?$/, '');
};

const fixPath = (path) => {
  if (!path) return '';
  if (/^https?:\/\//.test(path)) return path;
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${getAssetBaseUrl()}${normalizedPath}`;
};

const normalizeTag = (tag) => {
  if (!tag) return null;
  if (typeof tag === 'object') {
    return {
      text: tag.text || tag.name || '',
      class: tag.class || ''
    };
  }
  return {
    text: String(tag).trim(),
    class: ''
  };
};

const parseTags = (rawTags) => {
  if (!rawTags) return [];

  if (Array.isArray(rawTags)) {
    return rawTags.map(normalizeTag).filter(tag => tag && tag.text);
  }

  if (typeof rawTags === 'string') {
    const trimmed = rawTags.trim();
    if (!trimmed) return [];

    if (trimmed.startsWith('[') || trimmed.startsWith('{')) {
      try {
        const parsed = JSON.parse(trimmed);
        return parseTags(parsed);
      } catch (e) {
        console.error('解析 Tags JSON 失败', e, rawTags);
      }
    }

    return trimmed
      .split(/[，,、|]/)
      .map(item => normalizeTag(item))
      .filter(tag => tag && tag.text);
  }

  return [normalizeTag(rawTags)].filter(tag => tag && tag.text);
};

const sortByIdAsc = (list = []) => {
  return [...list].sort((left, right) => {
    const leftId = Number(left && left.id);
    const rightId = Number(right && right.id);

    if (Number.isNaN(leftId) && Number.isNaN(rightId)) return 0;
    if (Number.isNaN(leftId)) return 1;
    if (Number.isNaN(rightId)) return -1;

    return leftId - rightId;
  });
};

Page({
  /**
   * 页面的初始数据
   */
  data: {
    // --- 布局参数 (适配不同机型) ---
    statusBarHeight: getApp().globalData.statusBarHeight,
    navContentHeight: getApp().globalData.navContentHeight,
    navBarHeight: getApp().globalData.navBarHeight,

    // --- 页面数据 ---
    banner: {},       // 首页 Banner 配置
    notice: {},       // 系统公告数据
    companies: [],    // 保险公司列表 (Tabs 菜单)
    products: [],     // 所有产品列表
    
    // --- 交互状态 ---
    activeTab: '',       // 当前选中的公司 Tab ID
    showTabs: true,      // 是否显示 Tabs (公司数 > 1)
    swiperCurrent: 0,    // 当前产品轮播图索引
    swiperHeight: 600,   // 产品轮播图动态高度
    
    // --- 弹窗状态 ---
    noticeModalVisible: false,   // 公告弹窗是否渲染
    noticeModalShow: false,      // 公告弹窗显示动画类控制
    activityModalVisible: false, // 活动弹窗是否渲染
    activityModalShow: false,    // 活动弹窗显示动画类控制
    activity: {},                // 活动弹窗配置数据
    dontShowAgain: false         // 用户勾选"不再显示"的状态
  },

  onLoad() {
    this.initData();
  },

  /**
   * 从后端接口动态加载首页全部数据
   * 接口地址: /common/home
   * 包含：动态公告(notice)、活动(activity)、横幅(banner)、大纲课程(courses)->转换为companies、具体考试科目(subjects)->转换为products
   */
  initData() {
    if (getApp().globalData.isProduction) {
      // 调用真实的生产环境接口
      get(api.HOME_URL, {}).then(res => {
        // res 即为后端返回的数据，或者解构后的 data
        const data = res || {};
        this.processInitData(data);
      }).catch(err => {
        console.error("获取首页动态数据失败", err);
      });
      get(api.EXAM_CMMMON_HOME, {}).then(res => {
        // res 即为后端返回的数据，或者解构后的 data
        const data = res || {};
        this.processInitExamData(data);
      }).catch(err => {
        console.error("获取首页动态数据失败", err);
      });
    } else {
      // 【开发期临时 MOCK】接口未好前，通过 dataLoader 加载本地静态 Mock 配置
      console.warn('⚠️ [IndexPage] 当前运行在 Mock 模式，使用本地 config_index.json 数据');
      dataLoader.loadConfig('index').then(data => {
        if (data) {
           this.processInitData(data);
        } else {
           console.error('[IndexPage] 加载本地 mock 配置失败');
        }
      }).catch(err => {
        console.error("加载本地 mock 配置失败", err);
      });
    }
  },

  /**
   * 提取出的核心数据解析渲染逻辑
   */
  processInitData(data) {
    // 2. 处理公告 (Notice) HTML 内容拼接
    const notice = data.notice || {};
    // 确保 notice.text 有值 (UI上滚动的单行文本)
    if (!notice.text && notice.modalIntro) {
      notice.text = notice.modalIntro;
    }
    
    if (notice.modalIntro) {
      if (notice.modalList) {
        let list = [];
        try {
          // 兼容字符串或数组格式
          list = typeof notice.modalList === 'string' ? JSON.parse(notice.modalList) : notice.modalList;
        } catch (e) {
          console.error('解析 notice.modalList 失败', e);
        }
        // 生成列表 HTML
        const listHtml = (list || []).map(item => `<li style="margin-bottom: 4px;list-style: none;">${item}</li>`).join('');
        notice.modalHtml = `
        <div style="font-size: 14px; color: #666; line-height: 1.6;">
          <p style="margin-bottom: 8px;">${notice.modalIntro}</p>
          <ul style="margin: 8px 0 8px 20px; padding: 0;">${listHtml}</ul>
        </div>`;
      } else {
        notice.modalHtml = `
        <div style="font-size: 14px; color: #666; line-height: 1.6;">
          <p style="margin-bottom: 8px;">${notice.modalIntro}</p>
        </div>`;
      }
    }

    // 3. 处理活动弹窗逻辑 (Activity Popup)
    const activity = data.activity || {};
    if (activity && activity.active) {
      // 检查用户是否勾选过"不再显示"
      const dontShow = wx.getStorageSync('activity_dont_show_' + activity.id);
      let shouldShow = !dontShow;

      // 检查受众限制
      if (shouldShow) {
        const token = wx.getStorageSync('token');
        const isLogged = !!token;
        if (activity.audience === 'LOGGED_ONLY' && !isLogged) {
          shouldShow = false;
        }
      }

      if (shouldShow) {
        this.setData({
          activity: {
            ...activity,
            popImgUrl: fixPath(activity.popImgUrl)
          },
          activityModalVisible: true
        });
        // 延迟添加动画类
        setTimeout(() => {
          this.setData({ activityModalShow: true });
        }, 500);
      }
    }

    // 5. 将所有数据派发渲染
    this.setData({
      
      notice,
      activity
    }, () => {
      this.updateSwiperHeight(0);
    });
  },

  processInitExamData(data){
    // 1. 处理 Banner
    const banner = data.banner || {};
    if (banner.imgUrl) banner.imgUrl = fixPath(banner.imgUrl);
    const courses = sortByIdAsc(data.courses || []);
    const subjects = sortByIdAsc(data.subjects || []);
    // 将 Courses 映射为 WXML 兼容的 companies 格式
    const companies = courses.map(c => ({
      id: c.id || c.code,
      name: c.name || c.code
    }));

    // 将 Subjects 映射为 WXML 兼容的 products 格式
    const products = subjects.map(s => {
      const tagList = parseTags(s.tags);

      return {
        id: s.id,
        // 容错: 后端可能返回骆驼峰 courseId 或下划线 course_id
        companyId: s.courseId || s.course_id, 
        companyName: s.short_name || s.shortName || s.name, // 注入 companyName (WXML中需要渲染封面上的小角标)
        code: s.code, // 如 'p1', 'p2'
        imgUrl: fixPath(s.coverImage || s.cover_image || s.coverUrl),
        title: s.name || s.short_name || s.shortName, // 优先完整名
        desc: s.description || s.remark,
        tags: tagList,
        link: '/pages/course/course' // 固定跳转到课程概览闭环
      };
    });

    // 将 Subjects 按外键塞入对应的 Course(company) 下
    companies.forEach(comp => {
      comp.productList = products.filter(p => String(p.companyId) === String(comp.id));
    });

    const showTabs = companies.length > 1;
    const defaultTab = companies.length > 0 ? companies[0].id : '';

    // 5. 将所有数据派发渲染
    this.setData({
      banner,
      companies,
      products,
      activeTab: defaultTab,
      showTabs,
      swiperCurrent: 0
    }, () => {
      this.updateSwiperHeight(0);
    });
  },

  /**
   * 监听 Swiper 滑动切换
   */
  onSwiperChange(e) {
    const idx = e.detail.current;
    if (this.data.swiperCurrent === idx) return;
    
    // 同步更新 Tab 选中状态
    const comp = this.data.companies[idx];
    if (comp) {
        this.setData({
            activeTab: comp.id,
            swiperCurrent: idx
        });
        this.updateSwiperHeight(idx);
    }
  },

  /**
   * 动态计算 Swiper 高度
   * 因为 Swiper 默认定高，需根据内容高度自适应，否则会出现留白或截断
   */
  updateSwiperHeight(idx) {
    // 延迟确保 UI 渲染完成
    setTimeout(() => {
      const query = wx.createSelectorQuery();
      query.select(`#product-list-${idx}`).boundingClientRect();
      query.exec(res => {
          if (res && res[0]) {
              const height = res[0].height + 20; // 增加底部 padding
              // 设置最小高度 300px
              this.setData({ swiperHeight: Math.max(height, 300) });
          }
      });
    }, 100);
  },

  /**
   * 点击 Tab 切换
   */
  onTabTap(e) {
    const id = e.currentTarget.dataset.id;
    if (this.data.activeTab === id) return;

    const idx = this.data.companies.findIndex(c => c.id === id);
    if(idx !== -1) {
        this.setData({ 
          activeTab: id,
          swiperCurrent: idx
        });
        this.updateSwiperHeight(idx);
    }
  },

  /**
   * 点击产品卡片跳转
   */
  onProductTap(e) {
    const { id, companyId, code, link, company, type, title, imgUrl } = e.currentTarget.dataset;
    console.log('onProductTap triggered', { id, companyId, code, link, company, type, title, imgUrl });
    
    if (!code) {
        console.warn('Missing code in dataset, navigation aborted.');
        return;
    }
    
    // 优先使用此处配置的 link，默认为 input 测算页
    const targetPath = link || '/pages/course/course';
    const url = `${targetPath}?id=${id || ''}&courseId=${companyId || ''}&code=${code}&title=${encodeURIComponent(title || '')}&type=${type || ''}&imgUrl=${encodeURIComponent(imgUrl || '')}`;
    console.log('Navigating to:', url);
    
    wx.navigateTo({
      url: url,
      success: () => console.log('Navigation success'),
      fail: (err) => console.error('Navigation failed', err)
    });
  },

  // --- 公告弹窗控制 ---
  showNotice() {
    this.setData({ noticeModalVisible: true });
    setTimeout(() => {
      this.setData({ noticeModalShow: true });
    }, 10);
  },

  hideNotice() {
    this.setData({ noticeModalShow: false });
    setTimeout(() => {
      this.setData({ noticeModalVisible: false });
    }, 300);
  },

  // --- 活动弹窗控制 ---
  
  /**
   * 关闭活动弹窗
   * 如果用户勾选了"不再显示"，将状态写入 Storage
   */
  hideActivity() {
    const { activity, dontShowAgain } = this.data;
    if (activity && activity.id && dontShowAgain) {
        wx.setStorageSync('activity_dont_show_' + activity.id, true);
    }

    this.setData({ activityModalShow: false });
    setTimeout(() => {
        this.setData({ activityModalVisible: false });
    }, 300);
  },

  // 切换"不再显示"复选框状态
  toggleDontShow() {
      this.setData({
          dontShowAgain: !this.data.dontShowAgain
      });
  },

  // 点击活动弹窗图片/按钮
  onActivityTap() {
      const { link } = this.data.activity;
      this.hideActivity();
      if (link) {
          wx.navigateTo({ url: link });
      }
  },

  // 通用跳转方法
  navigateTo(e) {
    const url = e.currentTarget.dataset.url;
    if (url) {
      wx.navigateTo({ url });
    }
  },

  // 阻止冒泡
  stopProgation() {},

  /**
   * 分享设置：朋友圈分享 (基于白皮书 1.1 核心目标：7天通过)
   */
  onShareTimeline(){
    return {
      title: 'IIQE 千题刷 - 智能算法助你 7 天速通保险持牌考试',
      path: '/pages/index/index',
      imageUrl: this.data.banner.imgUrl || 'https://yuyukid.com/images/logo.png'
    };
  },

  /**
   * 分享设置：发送给朋友 (突出核心卖点：智能错题重排)
   */
  onShareAppMessage(res) {
    return {
      title: '正在考保险牌照？试试这个智能错题重排系统，考前极限提分！',
      path: '/pages/index/index',
      imageUrl: this.data.banner.imgUrl
    };
  }
});
