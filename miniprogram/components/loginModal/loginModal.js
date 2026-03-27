const app = getApp();
const { request, post } = require('../../utils/request.js'); // 引入请求封装
const dataLoader = require('../../utils/dataLoader.js');

Component({
  properties: {
    // 控制弹窗显示/隐藏
    showModal: {
      type: Boolean,
      value: false
    },
    modalConfig:{
      type:Object,
      value:{}
    }
  },

  data: {
    phone: '', // 手机号
    code: '', // 验证码
    codeText: '获取验证码', // 验证码按钮文字
    countdown: 0, // 倒计时
    timer: null, // 定时器
    // modalConfig:null
  },

  lifetimes: {
    attached() {
      this.initModalConfig();
    }
  },

  watch: {
    // 监听showModal变化，重置表单
    showModal(newVal) {
      if (!newVal) {
        // app.globalData.isLoginModalShow = false;
        this.resetForm();
      } else {
        this.initModalConfig();
      }
    }
  },

  methods: {
    async initModalConfig() {
      if (!this.data.modalConfig || Object.keys(this.data.modalConfig).length === 0) {
        try {
          const config = await dataLoader.loadConfig('system');
          if (config && config.common && config.common.modals) {
            this.setData({ modalConfig: config.common.modals });
          }
        } catch (e) {
          console.error("加载登录弹窗配置失败", e);
        }
      }
    },

    performLogin(){
      const _this = this;

      // 测试环境：不接入真实微信相关接口，仅做演示/模拟
      if (!app.globalData.isProduction) {
        // 方式1：如果你在后端对 'test_mock_code' 做了专门的后门处理，可以向后端发请求换取真实 token
        // _this.doLogin('test_mock_code'); 
        
        // 方式2：直接纯前端演示，不调后端接口
        wx.showToast({ title: '模拟登录成功', icon: 'success' });
        app.globalData.token = 'mock_test_token_12345';
        app.globalData.isLogin = true;
        app.globalData.isLoginModalShow = false;
        wx.setStorageSync('token', 'mock_test_token_12345');
        
        const mockUserInfo = {
          id: 9999,
          nickname: '测试用户',
          avatar: '/images/default-avatar.png'
        };
        wx.setStorageSync('userInfo', mockUserInfo);
        
        _this.hideModal();
        _this.triggerEvent('loginSuccess');
        return;
      }

      // C-P0-2 修复: 移除 mock 登录, 直接走真实 wx.login 流程
      wx.login({
        success (res) {
          if (res.code) {
           _this.doLogin(res.code);
          } else {
            console.log('登录失败！' + res.errMsg)
            wx.showToast({ title: res.errMsg || '登录失败', icon: 'none' });
          }
        },
        fail(err) {
          wx.showToast({ title: err.errMsg || '登录失败', icon: 'none' });
        }
      })
    },

    // // 输入手机号
    // onPhoneInput(e) {
    //   this.setData({ phone: e.detail.value });
    // },

    // // 输入验证码
    // onCodeInput(e) {
    //   this.setData({ code: e.detail.value });
    // },

    // // 获取验证码
    // getCode() {
    //   const { phone, countdown } = this.data;
    //   if (countdown > 0) return;
    //   if (!/^1[3-9]\d{9}$/.test(phone)) {
    //     wx.showToast({ title: '请输入正确的手机号', icon: 'none' });
    //     return;
    //   }

    //   // 调用获取验证码接口
    //   request({
    //     url: '/user/getCode',
    //     method: 'POST',
    //     data: { phone }
    //   }).then(() => {
    //     wx.showToast({ title: '验证码已发送', icon: 'none' });
    //     // 开始倒计时
    //     this.startCountdown();
    //   }).catch((err) => {
    //     wx.showToast({ title: err.msg || '获取验证码失败', icon: 'none' });
    //   });
    // },

    // // 倒计时逻辑
    // startCountdown() {
    //   let countdown = 60;
    //   this.setData({ countdown, codeText: `${countdown}s后重新获取` });
    //   const timer = setInterval(() => {
    //     countdown--;
    //     if (countdown <= 0) {
    //       clearInterval(timer);
    //       this.setData({ countdown: 0, codeText: '获取验证码' });
    //       return;
    //     }
    //     this.setData({ countdown, codeText: `${countdown}s后重新获取` });
    //   }, 1000);
    //   this.setData({ timer });
    // },

    // 执行登录
    doLogin(code) {
      // 调用登录接口
      post('/login/xcx',{code:code}).then((res) => {
        // 登录成功，更新全局状态
        app.globalData.token = res.token;
        app.globalData.isLogin = true;
        app.globalData.isLoginModalShow = false;
        
        // 保存token到本地缓存
        wx.setStorageSync('token', res.token);
        
        // 关闭弹窗
        this.hideModal();
        
        // 提示登录成功
        wx.showToast({ title: '登录成功', icon: 'success' });
        
        // 触发登录成功事件，供页面监听
        this.triggerEvent('loginSuccess');
      }).catch((err) => {
        wx.showToast({ title: err.msg || '登录失败', icon: 'none' });
      });
    },

    // 取消登录
    cancelLogin() {
      this.triggerEvent('loginCancel');
      this.hideModal();
    },

    // 关闭弹窗
    hideModal() {
      this.setData({ showModal: false });
      // 清空定时器
      if (this.data.timer) {
        clearInterval(this.data.timer);
        this.setData({ timer: null });
      }
      // 重置全局弹窗状态
      app.globalData.isLoginModalShow = false;
      // 触发弹窗关闭事件
      this.triggerEvent('modalClose');
    },

    // 阻止冒泡
    stopProgation() {},

    // 重置表单
    resetForm() {
      this.setData({
        phone: '',
        code: '',
        codeText: '获取验证码',
        countdown: 0
      });
      if (this.data.timer) {
        clearInterval(this.data.timer);
        this.setData({ timer: null });
      }
    }
  },

  detached() {
    // 组件销毁时清空定时器
    if (this.data.timer) {
      clearInterval(this.data.timer);
    }
  }
});