const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const { get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

const CONSTANTS = {
  API_INFO_URL: api.INVITE_INFO,
  API_RECEIVE_URL: api.INVITE_RECEIVE,
  LOADING_TIMEOUT: 10000, // 10秒超时防御
  DEFAULT_COUPON_ID: 'INVITE_AUTO_MATCH', // 默认推荐充值携带的优惠券ID
  PATH_HOME: '/pages/index/index',
  PATH_RECHARGE: '/pages/recharge/recharge',
  MOCK_DELAY: 500, // 测试环境接口延迟
  MOCK_MAX_PAGE: 3, // 测试环境最大分页
  PROMO_PRICE: 60 // 挽留弹窗中展示的优惠券价格
};

Page({
  data: {
    // 视图控制状态
    isInviteeView: true, // 是否为被邀请者视图（通过分享链接进入）
    isExistingMember: false, // 被邀请者是否已经是老会员
    
    // 邀请者数据
    myInviterId: '', // 当前有效用户的邀请ID（由后端接口验证资格后下发）
    inviteCount: 0, // 已邀请人数
    rewardDays: 0, // 已获得奖励天数
    inviteList: [], // 邀请记录列表
    
    // 弹窗控制状态
    showModal: false, // 是否显示邀请列表弹窗
    showRules: false, // 是否显示活动规则弹窗
    showLoginModal: false, // 登录弹窗控制

    // 定时器与防抖
    timerList: [], // 统一管理所有定时器
    isReceiving: false, // 领取奖励防重复点击锁

    // 页面配置与加载状态
    config: {}, // 兜底为空对象，防止使用 config.xxx 时引出报错
    isLoading: false, // 列表是否正在加载中
    isNoMoreData: false, // 列表是否已加载全部数据
    pageNo: 1, // 当前页码
    pageSize: 10, // 每页条数
    
    // 从后端接口获取的动态活动数据
    activityData: {
      heroTitle: '每邀请1位好友可领', // 顶部主标题
      heroHighlight: '7天高级会员', // 顶部高亮副标题
      giftDays: 7, // 赠送会员天数
      giftCoupon: 60 // 赠送优惠券金额
    }
  },

  /**
   * 生命周期函数--监听页面加载
   */
  onLoad: async function (options) {
    // 1. 加载静态页面配置（如活动规则、功能介绍等）
    await this.loadPageConfig();

    // 2. 判断进入页面的场景
    // 如果带有 inviterId 参数，说明是通过分享链接进入的被邀请者
    if (options && options.inviterId) {
      this.setData({ 
        isInviteeView: true,
        inviterId: options.inviterId 
      });

      // 模拟判断用户是否已经是会员 (实际开发中需调用后端接口判断)
      // 这里为了演示效果，假设带有 isMember=1 参数时为老会员
      if (options.isMember === '1') {
        this.setData({ isExistingMember: true });
      }
    } else {
      // 否则为邀请者本人进入（如从会员中心点击邀请好友）
      this.setData({ isInviteeView: false });
    }
    
    // 3. 获取用户个人的邀请数据及活动动态配置
    this.fetchUserInviteData();
  },

  /**
   * 生命周期函数--监听页面卸载
   */
  onUnload() {
    // 页面卸载时清理所有定时器
    if (this.data.timerList) {
      this.data.timerList.forEach(clearTimeout);
    }
    this.setData({
      timerList: [],
      isReceiving: false
    });
  },

  /**
   * 包装定时器入栈管理
   */
  _addTimer(timer) {
    this.data.timerList.push(timer);
    return timer;
  },

  /**
   * (工具) 生成随机的历史时间用于模拟数据
   */
  _getRandomTime() {
    const now = new Date();
    const randomDay = Math.floor(Math.random() * 7); // 近7天的随机历史
    now.setDate(now.getDate() - randomDay);
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')} ${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
  },

  /**
   * 加载页面静态配置并增加本地缓存防重复加载
   */
  async loadPageConfig() {
    try {
      // 尝试优先读取缓存
      const cache = wx.getStorageSync('invite_config_cache');
      if (cache) {
        this.setData({ config: cache });
      }
      // 异步防阻塞：获取最新配置并更新缓存覆盖
      const config = await dataLoader.loadConfig('invite');
      if (config) {
        this.setData({ config });
        wx.setStorageSync('invite_config_cache', config);
      }
    } catch (error) {
      console.error('[InvitePage] 加载邀请配置失败:', error);
    }
  },

  /**
   * 获取用户邀请数据及活动动态配置
   */
  async fetchUserInviteData() {
    this.setData({ isLoading: true });

    // 增加超时处理，纳入统一管理数组防泄漏假死
    const loadingTimer = this._addTimer(setTimeout(() => {
      this.setData({ isLoading: false });
      wx.showToast({ title: '加载超时，请检查网络', icon: 'none' });
    }, CONSTANTS.LOADING_TIMEOUT));

    try {
      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        const res = await get(CONSTANTS.API_INFO_URL, {}, { timeout: CONSTANTS.LOADING_TIMEOUT, showLoading: false });
        // reqeust.js 中通常把 code === 200 或业务逻辑映射做了，这里判断如果有返回即可
        if (res && res.activityData) { // 简单校验
          this.setData({
            myInviterId: res.userId || res.inviterId || '', // 接收后端下发的专属分享标识
            inviteCount: res.inviteCount || 0,
            rewardDays: res.rewardDays || 0,
            inviteList: res.inviteList || [],
            activityData: res.activityData || this.data.activityData,
            isLoading: false,
            isNoMoreData: false,
            pageNo: 1
          });
        } else {
           this.setData({ isLoading: false });
        }
      } else {
        // ========== 测试环境：使用模拟数据 ==========
        await this._mockFetchUserInviteData();
      }
    } catch (error) {
      console.error('[InvitePage] 获取记录及动态配置数据失败:', error);
      wx.showToast({ title: '获取数据失败', icon: 'none' });
      this.setData({ isLoading: false });
    } finally {
      clearTimeout(loadingTimer);
    }
  },

  /**
   * (测试环境) 动态模拟生成历史邀请首屏记录
   */
  _mockFetchUserInviteData() {
    return new Promise((resolve) => {
      this._addTimer(setTimeout(() => {
        this.setData({
          myInviterId: 'MOCK_USER_ID_888', // 模拟后端下发的邀请人ID
          inviteCount: Math.floor(Math.random() * 5) + 1, // 随机生成 1-5 人
          rewardDays: 7, 
          inviteList: [
            {
              name: `微信用户${Math.random().toString(36).substring(2, 7).toUpperCase()}`,
              time: this._getRandomTime(),
              days: 7,
              status: '未购买会员'
            }
          ],
          activityData: {
            heroTitle: '每邀请1位好友最高可领',
            heroHighlight: '37天高级会员',
            giftDays: 7,
            giftCoupon: 60
          },
          isLoading: false,
          isNoMoreData: false, // 改为 false 以允许加载更多
          pageNo: 1 // 重置页码
        });
        resolve();
      }, CONSTANTS.MOCK_DELAY));
    });
  },  /**
   * 触底加载更多邀请记录
   */
  async loadMoreInvites() {
    // 并发保护与无更多短路
    if (this.data.isLoading || this.data.isNoMoreData) return;

    this.setData({ isLoading: true });

    try {
      const nextPage = this.data.pageNo + 1;

      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        const res = await get(CONSTANTS.API_INFO_URL, { page: nextPage, pageSize: this.data.pageSize }, { showLoading: false });
        if (res && res.inviteList) {
          const newItems = res.inviteList || [];
          const noMore = newItems.length < this.data.pageSize;
          this.setData({
            inviteList: this.data.inviteList.concat(newItems),
            isLoading: false,
            isNoMoreData: noMore,
            pageNo: nextPage
          });
        } else {
          this.setData({ isLoading: false, isNoMoreData: true });
        }
      } else {
        // ========== 测试环境：使用模拟数据 ==========
        await this._mockLoadMoreInvites(nextPage);
      }
    } catch (err) {
      console.error('[InvitePage] 触底加载失败:', err);
      this.setData({ isLoading: false });
    }
  },

  /**
   * (测试环境) 动态模拟加载更多邀请记录
   */
  _mockLoadMoreInvites(nextPage) {
    return new Promise((resolve) => {
      this._addTimer(setTimeout(() => {
        // 模拟生成更多随机数据
        const newItems = [];
        for (let i = 0; i < 5; i++) {
          newItems.push({
            name: `微信用户${Math.random().toString(36).substring(2, 7).toUpperCase()}`,
            time: this._getRandomTime(),
            days: 7,
            status: i % 2 === 0 ? '已发放' : '未购买会员'
          });
        }

        // 测试环境模拟上限边界
        const noMore = nextPage >= CONSTANTS.MOCK_MAX_PAGE;

        this.setData({
          inviteList: this.data.inviteList.concat(newItems),
          isLoading: false,
          isNoMoreData: noMore,
          pageNo: nextPage
        });
        resolve();
      }, CONSTANTS.MOCK_DELAY));
    });
  },

  /**
   * 用户点击右上角分享或页面内分享按钮
   */
  onShareAppMessage: function () {
    // 强制从后端接口返回的数据中取值，防止未获活动权限的用户生成分享链接
    const inviterId = this.data.myInviterId;
    return {
      title: '好友邀您体验极速保险制作工具',
      // 携带邀请者ID进入识别身份，防丢失或无权限兜底返回首页
      path: inviterId ? `/pages/invite/invite?inviterId=${inviterId}` : CONSTANTS.PATH_HOME, 
      imageUrl: 'https://yuyukid.com/images/invite_cover.png' // 可选：自定义分享图片
    }
  },

  /**
   * 用户点击右上角分享到朋友圈
   */
  onShareTimeline: function() {
    const inviterId = this.data.myInviterId;
    return {
      title: '邀您体验极速保险制作工具',
      // 朋友圈分享只能携带 query 参数，不能定义 path
      query: inviterId ? `inviterId=${inviterId}` : '',
      imageUrl: 'https://yuyukid.com/images/invite_cover.png'
    }
  },

  /**
   * 显示邀请列表弹窗
   */
  showInviteList() {
    this.setData({ showModal: true });
  },

  /**
   * 隐藏邀请列表弹窗
   */
  hideInviteList() {
    this.setData({ showModal: false });
  },

  /**
   * 显示活动规则弹窗
   */
  showRules() {
    this.setData({ showRules: true });
  },

  /**
   * 隐藏活动规则弹窗
   */
  hideRules() {
    this.setData({ showRules: false });
  },

  /**
   * 被邀请者点击领取礼包
   */
  receiveGift() {
    // 防抖：防止重复点击
    if (this.data.isReceiving) return;

    // 1. 获取登录 Token 并做有效性校验 (目前仅简单判断，根据后续鉴权中心改造)
    const token = wx.getStorageSync('token');
    
    // 这里增加有效性校验（需在真实场景中补全 utils.js 里的 token 验证方法）
    const isTokenValid = token ? true : false; // 真实场景中替换为: app.utils.auth.checkTokenValid(token); 
    
    if (token && isTokenValid) {
      // 1.1 如果已登录且Token有效，直接调用领取接口
      this.doReceiveReward();
    } else {
      // 1.2 未登录或 Token 失效，唤起登录/绑定手机号弹窗
      this.setData({ showLoginModal: true });
    }
  },

  /**
   * 登录成功后的回调
   */
  onLoginSuccess() {
    this.setData({ showLoginModal: false });
    // 登录完成后，自动执行领取逻辑
    this.doReceiveReward();
  },

  /**
   * 弹窗关闭回调
   */
  onModalClose() {
    this.setData({ showLoginModal: false });
  },

  /**
   * 执行领取动作（调用后端）
   */
  async doReceiveReward() {
    // 增加并发执行锁
    if (this.data.isReceiving) return;
    this.setData({ isReceiving: true });
    wx.showLoading({ title: '权益发放中...', mask: true });

    try {
      if (app.globalData.isProduction) {
        // ========== 生产环境：请求后端接口 ==========
        const inviterId = this.data.inviterId;
        if (!inviterId) {
          throw { msg: '参数缺少部分邀请人信息，请重新通过点击分享链接进入' };
        }

        const res = await post(CONSTANTS.API_RECEIVE_URL, { inviterId });
        wx.hideLoading();
        
        // 埋点报送：成功后归档
        // wx.reportAnalytics('invite_receive_success', { inviterId });

        // 根据后端响应处理
        wx.showToast({ title: '会员与优惠券已到账', icon: 'none', duration: 2000 });
        this._showRechargeGuide(res.userCouponId || CONSTANTS.DEFAULT_COUPON_ID);

      } else {
        // ========== 测试环境：使用模拟数据 ==========
        // 模拟调用成功延迟
        this._addTimer(setTimeout(() => {
          wx.hideLoading();

          // 1. 提示领取成功
          wx.showToast({ title: '7天会员+60元券已到账', icon: 'none', duration: 2000 });

          // 2. 引导用户去使用优惠券充值
          this._showRechargeGuide(CONSTANTS.DEFAULT_COUPON_ID);
        }, CONSTANTS.MOCK_DELAY));
      }
    } catch (err) {
      wx.hideLoading();
      
      // 精细化错误处理
      let errorMsg = '领取失败，请重试';
      if (err && err.code) {
        switch(err.code) {
          case 401: errorMsg = '登录状态已失效，请重新登录'; break;
          case 403: errorMsg = '您已领取过该邀请权益，请勿重复领取'; break;
          case 500: errorMsg = '当前网络线路繁忙，请稍后再试'; break;
          default: errorMsg = err.msg || errorMsg;
        }
      } else if (err && err.msg) {
        errorMsg = err.msg;
      }

      wx.showToast({ title: errorMsg, icon: 'none', duration: 3000 });
      console.error('[InvitePage] 领取奖励接口异常:', err);
    } finally {
      this.setData({ isReceiving: false });
    }
  },  /**
   * 引导用户充值动作
   * 双层弹窗的设计目的：
   * 1. 首层弹窗强调当前获得的大额优惠，增加"沉没成本"感知；
   * 2. 二层弹窗为"挽留弹窗"，进一步强调放弃的损失，提升直接向充值页转化率。
   */
  _showRechargeGuide(couponId) {
    // 延迟一点时间让用户看清提示，将定时器挂载在实例便于卸载时清理
    this._addTimer(setTimeout(() => {
      wx.showModal({
        title: '奖励已到账',
        content: `恭喜您成功获取7天会员，目前所有题库特权均已解锁！\n此外还有一张满减抵用券（如使用仅需${CONSTANTS.PROMO_PRICE}元），立即充值享受最大折扣！`,
        showCancel: true,
        cancelText: '狠心错过',
        confirmText: '去使用',
        success: (res) => {
          if (res.confirm) {
            wx.navigateTo({
              url: `/pages/recharge/recharge?couponId=${couponId}`
            });
          } else if (res.cancel) {
            // ========== 挽留弹窗逻辑 ==========
            wx.showModal({
              title: '温馨提示',
              content: '您的7天免费会员和抵扣优惠券已加入账户！现在使用立享折上折，错过不再有！',
              confirmText: '立即使用',
              cancelText: '狠心离开',
              success: (res2) => {
                if (res2.confirm) {
                  wx.navigateTo({
                    url: `/pages/recharge/recharge?couponId=${couponId}`
                  });
                }
              }
            });
          }
        }
      });
    }, 1200));
  },

  /**
   * 老会员点击前往首页
   */
  goToHome() {
    wx.switchTab({
      url: CONSTANTS.PATH_HOME 
    });
  },

  /**
   * 页面相关事件处理函数--监听用户下拉动作
   */
  onPullDownRefresh() {
    // 重新获取最新数据：重置页码、列表
    this.setData({
      inviteList: [],
      pageNo: 1,
      isNoMoreData: false
    });
    // 调用 fetchUserInviteData 并在拿到结果后停止下拉动画 (此处通过.then或await支持都可以，这里处理简单)
    this.fetchUserInviteData().finally(() => {
      wx.stopPullDownRefresh();
    });
  },

  /**
   * 页面上拉触底事件的处理函数
   */
  onReachBottom() {
    this.loadMoreInvites();
  },
});