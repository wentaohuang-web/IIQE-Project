const dataLoader = require('../../utils/dataLoader.js');
const { request, get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
const app = getApp();

Page({
  data: {
    // 页面配置数据
    rechargeConfig: {},
    
    // 套餐相关状态
    selectedGoodsId: '',      // 当前选中的套餐ID
    selectedPackageIndex: 0,  // 当前选中的套餐索引
    
    // 优惠券/优惠码相关状态
    couponCode: '',           // 用户手动输入的优惠码
    userCouponId: '',         // 用户已有的优惠券唯一ID（如从邀请链接带入）
    couponMsg: '',            // 优惠验证后的提示信息
    isCouponValid: false,     // 优惠是否有效
    couponList: [],           // 可用优惠券
    showCouponDropdown: false,
    isValidating: false,
    
    // 价格相关状态
    originalPrice: 0,         // 原价（当前选中套餐的价格）
    discountAmount: 0,        // 优惠减免金额
    payPrice: 0               // 最终实付金额
  },

  /**
   * 生命周期函数--监听页面加载
   */
  onLoad: async function (options) {
    // 1. 加载本地/远程配置
    const configInput = await dataLoader.loadConfig('system');
    const configMember = await dataLoader.loadConfig('member');
    
    if (configInput && configInput.common && configInput.common.rechargePage) {
      const rechargeConfig = JSON.parse(JSON.stringify(configInput.common.rechargePage));
      rechargeConfig.packages = [];
      
      // 2. 设置会员状态文本
      const isBound = wx.getStorageSync('isWeChatBound');
      if (isBound) {
        rechargeConfig.memberStatus = configMember.rechargeText ? configMember.rechargeText.memberStatus : "尊享会员";
        rechargeConfig.memberStatusBound = configMember.rechargeText ? configMember.rechargeText.memberStatusBound : "已激活";
      }
      
      // 3. 设置页面标题
      if (rechargeConfig.headerTitle) {
        wx.setNavigationBarTitle({
          title: rechargeConfig.headerTitle
        });
      }

      // 4. 优先渲染页面基础配置，避免异步期间白屏
      this.setData({ rechargeConfig });

      // 5. 测试环境加载 mock 套餐；生产环境请求后端并兜底 mock
      if (!app.globalData.isProduction) {
        const mockGoods = this.getMockGoodsList(rechargeConfig);
        this.applyGoodsList(rechargeConfig, mockGoods, options);
        return;
      }

      post(api.COMMON_GOODS,{}).then(res => {
        this.applyGoodsList(rechargeConfig, res, options);
      }).catch(() => {
        const mockGoods = this.getMockGoodsList(rechargeConfig);
        this.applyGoodsList(rechargeConfig, mockGoods, options);
        wx.showToast({ title: '套餐加载失败，已切换为演示数据', icon: 'none' });
      });
    }
  },

  getMockGoodsList(rechargeConfig) {
    const configPackages = rechargeConfig && Array.isArray(rechargeConfig.packages)
      ? rechargeConfig.packages
      : [];

    if (configPackages.length > 0) {
      return configPackages.map((item, index) => ({
        id: item.goodsId || index + 1,
        goodsName: item.goodsName || item.title || `会员套餐${index + 1}`,
        goodsPrice: item.goodsPrice || item.price || 299,
        underlinePrice: item.underlinePrice || item.oldPrice || item.price || 399,
        remark: item.remark || item.benefit || '解锁高级权益',
        tag: item.tag || '',
        days: item.days || 30
      }));
    }

    return [
      {
        id: 1,
        goodsName: '包月会员',
        goodsPrice: 299,
        underlinePrice: 399,
        remark: '无限次刷题 + 会员权益',
        tag: '热销',
        days: 30
      },
      {
        id: 2,
        goodsName: '季度会员',
        goodsPrice: 699,
        underlinePrice: 999,
        remark: '适合系统冲刺备考',
        tag: '推荐',
        days: 90
      },
      {
        id: 3,
        goodsName: '年度会员',
        goodsPrice: 1999,
        underlinePrice: 2999,
        remark: '全年畅学，更省心',
        tag: '超值',
        days: 365
      }
    ];
  },

  applyGoodsList(rechargeConfig, goodsList, options) {
    const safeList = Array.isArray(goodsList) ? goodsList : [];
    const packages = safeList.map((item, index) => ({
      title: item.goodsName,
      price: item.goodsPrice,
      oldPrice: item.underlinePrice,
      benefit: item.remark,
      tag: item.tag,
      desc: '有效期' + item.days + '天',
      active: index === 0,
      goodsId: item.id
    }));

    rechargeConfig.packages = packages;
    this.setData({ rechargeConfig });

    if (packages.length > 0) {
      this.selectPackage({ currentTarget: { dataset: { index: 0 } } });
    }

    this.fetchCoupons();
    this.initExternalCoupon(options);
  },

  fetchCoupons() {
    post(api.COUPON_MEMBER_LIST, {}, { showLoading: false }).then(res => {
      if (res && Array.isArray(res) && res.length > 0) {
        this.setData({ couponList: res });
        const defaultCode = (res[0] && typeof res[0].code === 'string') ? res[0].code.trim() : '';
        if (!this.data.couponCode && !this.data.userCouponId && defaultCode) {
          this.setData({ couponCode: defaultCode });
          this.handleApplyCoupon();
        }
      }
    }).catch(() => {});
  },

  handleOpenCouponPopup() {
    this.setData({ showCouponDropdown: true });
  },

  handleCloseCouponPopup() {
    this.setData({ showCouponDropdown: false });
  },

  selectCouponFromList(e) {
    const code = e.currentTarget.dataset.code;
    this.setData({
      couponCode: code,
      userCouponId: '',
      couponMsg: '',
      isCouponValid: false,
      showCouponDropdown: false
    });
    this.handleApplyCoupon();
  },

  /**
   * 初始化外部传入的优惠券/优惠码
   */
  initExternalCoupon(options) {
    if (!options) return;

    const externalCouponId = options.userCouponId || options.couponId;

    // 检查 userCouponId (个人优惠券)
    if (externalCouponId) {
      this.setData({ userCouponId: externalCouponId });
      // 如果是自动匹配标记，给一个友好的UI显示文本
      if (externalCouponId === 'INVITE_AUTO_MATCH') {
         this.setData({ couponCode: '新人专享邀新券' }); 
      }
      this.handleApplyCoupon();
    }
  },

  /**
   * 用户点击选择套餐
   */
  selectPackage(e) {
    const index = e.currentTarget.dataset.index;
    const packages = this.data.rechargeConfig.packages.map((p, i) => ({
      ...p,
      active: i === index
    }));
    
    const selectedPkg = packages[index];
    const price = parseFloat(selectedPkg.price);

    // 切换套餐时，重置价格和优惠状态
    this.setData({ 
      'rechargeConfig.packages': packages,
      selectedGoodsId: selectedPkg.goodsId,
      selectedPackageIndex: index,
      originalPrice: price,
      payPrice: price,        // 默认实付等于原价
      discountAmount: 0,      // 重置优惠金额
      isCouponValid: false,   // 重置优惠有效状态
      couponMsg: '',          // 清空提示
      'rechargeConfig.btnSubmit': `立即充值 ¥${price}` // 更新按钮文字
    });

    // 如果当前输入框有优惠码或已绑定券ID，自动重新验证
    if (this.data.couponCode || this.data.userCouponId) {
       this.handleApplyCoupon();
    }
  },

  /**
   * 监听优惠码输入框变化
   */
  handleCouponInput(e) {
    this.setData({
      couponCode: (e.detail.value || '').trim(),
      userCouponId: '',       // 用户手动输入时，清空选定的优惠券ID，防止冲突
      couponMsg: '',
      isCouponValid: false
    });
  },

  /**
   * 应用/验证优惠码
   */
  handleApplyCoupon() {
    const { couponCode, userCouponId, selectedGoodsId, originalPrice, isValidating } = this.data;
    
    if (!couponCode && !userCouponId) return;
    
    if (!selectedGoodsId) {
      wx.showToast({ title: '请先选择套餐', icon: 'none' });
      return;
    }

    if (isValidating) return;
    this.setData({ isValidating: true });
    wx.showLoading({ title: '正在验证优惠...' });

    // 调用后端接口统一计算优惠逻辑
    post(api.COUPON_CHECK, { 
      code: couponCode, 
      userCouponId: userCouponId,
      goodsId: selectedGoodsId,
      price: originalPrice 
    }).then(res => {
      wx.hideLoading();
      this.setData({ isValidating: false });
      
      // 后端返回字段：valid, discountAmount, finalPrice, msg
      if (res && res.valid) {
        const finalPrice = parseFloat(res.finalPrice).toFixed(2);
        this.setData({
          isCouponValid: true,
          couponMsg: res.msg || '优惠已生效',
          discountAmount: parseFloat(res.discountAmount || 0).toFixed(2),
          payPrice: finalPrice,
          'rechargeConfig.btnSubmit': `立即充值 ¥${finalPrice}`
        });
      } else {
        // 验证失败，恢复原价
        const origPriceStr = originalPrice.toFixed(2);
        this.setData({
          isCouponValid: false,
          couponMsg: res.msg || '优惠码无效',
          discountAmount: 0,
          payPrice: origPriceStr,
          'rechargeConfig.btnSubmit': `立即充值 ¥${origPriceStr}`
        });
      }
    }).catch(err => {
      wx.hideLoading();
      this.setData({ isValidating: false });
      wx.showToast({ title: '验证失败，请重试', icon: 'none' });
    });
  },

  /**
   * 点击立即充值按钮，提交订单
   */
  handleRechargeSubmit() {
    const { selectedGoodsId, userCouponId, couponCode, isCouponValid } = this.data;
    
    if (!selectedGoodsId) {
      wx.showToast({ title: '请选择充值套餐', icon: 'none' });
      return;
    }

    wx.showLoading({ title: '创建订单中...', mask: true });
    
    // 构造下单参数
    const params = { goodsId: selectedGoodsId };
    
    // 如果优惠有效，附加优惠参数（优先使用 userCouponId）
    if (isCouponValid) {
       if (userCouponId) {
          params.userCouponId = userCouponId;
       } else if (couponCode) {
          params.couponCode = couponCode;
       }
    }
    
    // 调用后端统一下单接口
    post(api.PAY_URL, params).then(res => {
      wx.hideLoading();
      const payPayload = this.normalizePayPayload(res);
      if (!payPayload || !payPayload.orderId) {
        wx.showToast({ title: '支付参数异常', icon: 'none' });
        return;
      }
      if (payPayload.noPay) {
        this.processPaymentSuccess(payPayload.orderId, true);
        return;
      }
      if (!payPayload.payParams) {
        wx.showToast({ title: '支付参数异常', icon: 'none' });
        return;
      }
      this.handleWxPay(payPayload.orderId, payPayload.payParams);
    }).catch(err => {
      wx.hideLoading();
      wx.showToast({ title: err.message || '创建订单失败', icon: 'none' });
    });
  },

  normalizePayPayload(res) {
    if (!res) return null;
    const topNoPay = res.noPay === true || res.payStatus === 'NOPAY' || res.data === 'NOPAY';

    if (res.orderId && (res.payParams || res.params)) {
      return {
        orderId: res.orderId,
        payParams: res.payParams || res.params,
        noPay: topNoPay
      };
    }

    if (res.payId && res.params) {
      return {
        orderId: res.payId,
        payParams: res.params,
        noPay: topNoPay
      };
    }

    if (topNoPay && (res.orderId || res.payId)) {
      return {
        orderId: res.orderId || res.payId,
        payParams: null,
        noPay: true
      };
    }

    if (typeof res.data === 'object' && res.data) {
      const data = res.data;
      const nestedNoPay = data.noPay === true || data.payStatus === 'NOPAY' || data.data === 'NOPAY';
      if (data.orderId && (data.payParams || data.params)) {
        return {
          orderId: data.orderId,
          payParams: data.payParams || data.params,
          noPay: nestedNoPay
        };
      }
      if (data.payId && data.params) {
        return {
          orderId: data.payId,
          payParams: data.params,
          noPay: nestedNoPay
        };
      }
      if (nestedNoPay && (data.orderId || data.payId)) {
        return {
          orderId: data.orderId || data.payId,
          payParams: null,
          noPay: true
        };
      }
    }

    if (typeof res.data === 'string') {
      if (res.data === 'NOPAY' && (res.orderId || res.payId)) {
        return {
          orderId: res.orderId || res.payId,
          payParams: null,
          noPay: true
        };
      }
      try {
        const data = JSON.parse(res.data);
        const parsedNoPay = data.noPay === true || data.payStatus === 'NOPAY' || data.data === 'NOPAY';
        if (data.orderId && (data.payParams || data.params)) {
          return {
            orderId: data.orderId,
            payParams: data.payParams || data.params,
            noPay: parsedNoPay
          };
        }
        if (data.payId && data.params) {
          return {
            orderId: data.payId,
            payParams: data.params,
            noPay: parsedNoPay
          };
        }
        if (parsedNoPay && (data.orderId || data.payId)) {
          return {
            orderId: data.orderId || data.payId,
            payParams: null,
            noPay: true
          };
        }
      } catch (e) {
        return null;
      }
    }

    return null;
  },

  /**
   * 调起微信支付
   */
  handleWxPay(orderId, payParams) {
    const _this = this;

    // 如果是测试环境，直接模拟微信支付成功/失败流程，不真实调用 wx.requestPayment
    if (!getApp().globalData.isProduction) {
      wx.showModal({
        title: '模拟微信支付',
        content: `【测试环境】是否模拟支付成功？\n订单号：${orderId}`,
        cancelText: '取消支付',
        confirmText: '支付成功',
        success(res) {
          if (res.confirm) {
            console.log('模拟支付成功：', orderId);
            _this.processPaymentSuccess(orderId);
          } else {
            console.log('模拟支付取消：', orderId);
            _this.processPaymentFail(orderId, { errMsg: 'requestPayment:fail cancel' });
          }
        }
      });
      return;
    }
    
    wx.requestPayment({
      timeStamp: (payParams.timestamp || payParams.timeStamp || '').toString(),
      nonceStr: payParams.nonceStr,
      package: payParams.package || ("prepay_id=" + payParams.prepayId),
      signType: payParams.signType,
      paySign: payParams.paySign,
      
      success: (res) => {
        console.log('支付成功：', res);
        _this.processPaymentSuccess(orderId);
      },
      fail: (res) => { 
        console.log('支付失败/取消：', res);
        _this.processPaymentFail(orderId, res);
      }
    });
  },

  /**
   * 支付成功后的处理逻辑
   */
  processPaymentSuccess(orderId, isNoPay = false) {
    wx.showLoading({ title: '同步权益中...' });
    
    const syncPromise = isNoPay ? Promise.resolve({}) : post(api.PAY_SUCCESS_URL+ '/' + orderId);
    syncPromise.then(res => {
      wx.hideLoading();
      wx.showToast({
        title: '充值成功',
        icon: 'success',
        duration: 2000
      });
      
      // 延迟返回上一页，让用户看到成功提示
      setTimeout(() => {
        wx.navigateBack();
      }, 2000);
    }).catch(err => {
      wx.hideLoading();
      wx.showToast({ title: '权益同步延迟，请稍后查看', icon: 'none' });
    });
  },

  /**
   * 支付失败/取消后的处理逻辑
   */
  processPaymentFail(orderId, res) {
    // 通知后端记录支付失败状态
    post(api.PAY_FAIL_URL + '/' + orderId).then(() => {
      // 可选：提示用户支付已取消
      // wx.showToast({ title: '支付已取消', icon: 'none' });
    }).catch(err => console.error(err));
  }
});
