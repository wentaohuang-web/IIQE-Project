const app = getApp();
const { post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const CONSTANTS = {
  API_SHARE_INFO_URL: api.MEMBER_COUPON_SHARE,
  LOADING_TIMEOUT: 10000, // 10秒超时防御
  SHARE_TITLE: '维港充电堡 - 您的专属保险管家',
  SHARE_PATH: '/pages/index/index'
};

/**
 * 分享券中心页面 logic
 * 原“推广中心”重构而来，专注于优惠券的分享与核销追踪
 */
Page({
  data: {
    stats: {
      totalCoupons: 0, // 拥有的分享券总数
      usedCount: 0     // 好友已核销总数
    },
    groupedCoupons: [], // 聚合后的待分享优惠券列表（按名称和有效期分组）
    usedRecords: [],    // 好友核销记录列表
    activeTab: 0,       // 当前激活的标签页索引 (0: 分享券, 1: 使用记录)
    isLoading: true,    // 页面加载状态
    timerList: []       // 定时器管理数组
  },

  /**
   * 生命周期函数--监听页面加载
   */
  onLoad() {
    this.loadCouponData();
  },

  /**
   * 生命周期函数--监听页面卸载
   */
  onUnload() {
    if (this.data.timerList) {
      this.data.timerList.forEach(clearTimeout);
    }
    this.setData({ timerList: [] });
  },

  /**
   * 注册定时器以便卸载时清理
   */
  _addTimer(timer) {
    this.data.timerList.push(timer);
    return timer;
  },

  /**
   * 切换标签页
   */
  switchTab(e) {
    const index = parseInt(e.currentTarget.dataset.index || 0); // 增加默认值兜底
    // 只有当点击不同的 tab 时才更新，避免重复渲染
    if (!isNaN(index) && this.data.activeTab !== index) {
      this.setData({
        activeTab: index
      });
    }
  },

  /**
   * 数据处理：将后端返回的扁平优惠券列表按名称和有效期进行聚合
   * 目的：避免同类型优惠券展示多张卡片，改为“共X张”并可展开查看所有券码的形式
   */
  processCoupons(coupons) {
    if (!Array.isArray(coupons)) return []; // 增加数组校验

    const groupedMap = {};
    coupons.forEach(item => {
      // 生成分组唯一键，使用 JSON.stringify 避免命名分隔符冲突
      const key = JSON.stringify({ n: item.name, e: item.expiry });
      
      // 如果该分组不存在，则初始化
      if (!groupedMap[key]) {
        groupedMap[key] = {
          name: item.name,
          type: item.type, // FREE: 免费, HALF: 半价, MINUS: 立减
          value: item.value,
          desc: item.desc,
          expiry: item.expiry,
          count: 0,
          codes: [],      // 聚合该分组下的所有券码
          expanded: false // UI状态：默认不展开券码列表
        };
      }
      
      // 将券码添加至分组中
      groupedMap[key].codes.push(item.code);
      groupedMap[key].count++;
    });
    
    // 返回数组形式
    return Object.values(groupedMap);
  },

  /**
   * 加载分享券及核销记录数据
   */
  async loadCouponData() {
    this.setData({ isLoading: true });

    // 增加超时处理防 loading 假死，提升用户体验
    const loadingTimer = this._addTimer(setTimeout(() => {
      this.setData({ isLoading: false });
      wx.showToast({ title: '加载超时，请检查网络', icon: 'none' });
    }, CONSTANTS.LOADING_TIMEOUT));

    try {
      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        const res = await post(CONSTANTS.API_SHARE_INFO_URL, {}, { timeout: CONSTANTS.LOADING_TIMEOUT, showLoading: false });
        if (res) {
          const stats = res.stats || { totalCoupons: 0, usedCount: 0 };
          const couponsData = res.myCoupons || [];
          const usedRecords = res.usedRecords || [];

          this.setData({
            stats,
            groupedCoupons: this.processCoupons(couponsData),
            usedRecords: usedRecords,
            isLoading: false
          });
        } else {
           this.setData({ isLoading: false });
        }
      } else {
        // ========== 测试环境：使用模拟数据 ==========
        // 【开发模式】模拟后端返回的扁平数据
        const mockRawCoupons = [
          { id: 101, code: 'FREE-8X9A', name: '好友专享包月免费券', type: 'FREE', value: '免费', desc: '仅限包月套餐可用', expiry: '2026-12-31' },
          { id: 104, code: 'FREE-2B3C', name: '好友专享包月免费券', type: 'FREE', value: '免费', desc: '仅限包月套餐可用', expiry: '2026-12-31' },
          { id: 105, code: 'FREE-9Y0Z', name: '好友专享包月免费券', type: 'FREE', value: '免费', desc: '仅限包月套餐可用', expiry: '2026-12-31' },
          { id: 102, code: 'HALF-B2C3', name: '年费半价券', type: 'HALF', value: '5折', desc: '仅限包年套餐可用', expiry: '2026-12-31' },
          { id: 106, code: 'HALF-X7Y8', name: '年费半价券', type: 'HALF', value: '5折', desc: '仅限包年套餐可用', expiry: '2026-12-31' },
          { id: 103, code: 'MINUS-60D', name: '新人立减券', type: 'MINUS', value: '¥60', desc: '全场通用', expiry: '2026-06-30' }
        ];

        this._addTimer(setTimeout(() => {
          this.setData({
            stats: { totalCoupons: mockRawCoupons.length, usedCount: 3 },
            groupedCoupons: this.processCoupons(mockRawCoupons), // 调用聚合函数
            usedRecords: [
              { id: 1, userId: 'u1', userName: '微信用户A', phone: '138****1234', avatar: 'https://yuyukid.com/images/default-avatar.jpg', useTime: '2026-02-20 14:30', couponName: '好友专享包月免费券', couponCode: 'FREE-8X9A' },
              { id: 2, userId: 'u2', userName: '李四', phone: '139****5678', avatar: 'https://yuyukid.com/images/default-avatar.jpg', useTime: '2026-02-21 09:15', couponName: '年费半价券', couponCode: 'HALF-B2C3' },
              { id: 3, userId: 'u3', userName: '王五', phone: '150****9012', avatar: 'https://yuyukid.com/images/default-avatar.jpg', useTime: '2026-02-22 10:00', couponName: '新人立减券', couponCode: 'MINUS-60D' }
            ],
            isLoading: false
          });
        }, 500));
      }
    } catch (error) {
      console.error('[Promotion] 加载数据失败:', error);
      wx.showToast({ title: '加载数据失败', icon: 'none' });
      this.setData({ isLoading: false });
    } finally {
      clearTimeout(loadingTimer);
    }
  },  /**
   * 交互：展开/收起券码列表
   */
  toggleExpand(e) {
    const index = e.currentTarget.dataset.index;
    const key = `groupedCoupons[${index}].expanded`;
    // 动态更新指定索引的展开状态
    this.setData({
      [key]: !this.data.groupedCoupons[index].expanded
    });
  },

  /**
   * 交互：复制优惠码到剪贴板
   */
  copyCode(e) {
    const code = e.currentTarget.dataset.code;
    if (!code) {
      wx.showToast({ title: '券码无效', icon: 'none' });
      return;
    }
    wx.setClipboardData({
      data: code,
      success: () => {
        wx.showToast({
          title: '券码已复制',
          icon: 'success'
        });
      }
    });
  },

  /**
   * 助教点击核销用户，发起学习情况查询（上帝视角防污染隔离架构）
   */
  goToReport(e) {
    const targetUserId = e.currentTarget.dataset.userid;
    if (!targetUserId) {
      wx.showToast({ title: '该用户暂无数据', icon: 'none' });
      return;
    }
    // 强行携带 readonly=true 和 targetUserId
    // 统一携带readonly和userId，贴合助教视角的只读需求
    const url = `/pages/report/report?readonly=true&userId=${targetUserId}`;
    wx.navigateTo({ url });
  },

  /**
   * 用户点击右上角分享
   * 由于已改为“复制券码”模式，此处仅保留默认分享，不再做特殊参数携带
   */
  onShareAppMessage() {
    return {
      title: CONSTANTS.SHARE_TITLE,
      path: CONSTANTS.SHARE_PATH
    };
  }
});