const app = getApp();
const { request, post } = require('../../utils/request.js');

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

  observers: {
    showModal(newVal) {
      if (!newVal) {
        this.resetForm();
      }
    }
  },

  data: {
    visible: false,
    show: false,
    avatarUrl: '',
    nickname: '',
    phone: '',
    code: '',
    email: '',
    counting: false,
    count: 60,
    validPhone: false,
    canSubmit: false
  },

  methods: {
    resetForm(){
      this.setData({
        avatarUrl: '',
        nickname: '',
        phone: '',
        code: '',
        email: '',
      })
    },
    show(defaultInfo = {}) {
      let nickname = defaultInfo.nickName || '';
      // 如果微信返回的是“微信用户”，则清空，让用户自行输入
      if (nickname === '微信用户') {
        nickname = '';
      }
      
      // this.setData({ 
      //   visible: true,
      //   nickname: nickname,
      //   avatarUrl: defaultInfo.avatarUrl || ''
      // }, () => {
      //   setTimeout(() => {
      //     this.setData({ show: true });
      //     this.checkSubmit();
      //   }, 50);
      // });
    },

    close() {
      this.setData({ showModal: false });
      app.globalData.isAuthModalShow = false;
      wx.navigateTo({
        url: '/pages/index/index'
      });
    },

    onCancel() {
      this.close();
      // this.triggerEvent('cancel');
    },

    preventMove() { return; },

    // Avatar
      onChooseAvatar(e) {
      const { avatarUrl } = e.detail;
      this.uploadAvatar(avatarUrl);
    },

     // 选择头像
     async uploadAvatar(avatarUrl) {
      await wx.uploadFile({
        // url:'https://api.yuyukid.com/exam-api/common/upload',
        url:'http://127.0.0.1:8080/api/common/upload',
        header:{
          'App-id':app.globalData.appId,
          token:app.globalData.token || ""
        },
        filePath: avatarUrl,
        name: 'file',
        formData: { },
        // 上传成功
        success: (res) => {
          var obj = JSON.parse(res.data);
          if(obj.code == 200){
            this.setData({ avatarUrl:obj.url });
             wx.hideLoading();
             wx.showToast({ title: '上传成功', icon: 'success' });
             this.checkSubmit();
          }else{

             wx.hideLoading();
             wx.showToast({ title: '上传失败', icon: 'error' });
          }
        }
      })
    },

    // Nickname
    onNicknameChange(e) {
      this.setData({ nickname: e.detail.value });
      this.checkSubmit();
    },
    
    onNicknameInput(e) {
      // Real-time update for some devices
      this.setData({ nickname: e.detail.value }); 
      this.checkSubmit();
    },

    // Phone
    onPhoneInput(e) {
      const phone = e.detail.value;
      const validPhone = /^1[3-9]\d{9}$/.test(phone);
      this.setData({ phone, validPhone });
      this.checkSubmit();
    },

    getPhoneNumber(e){
      console.log(e);
      // C-P0-3 修复: 赋值 = 改为严格比较 ===
      if(e.detail.errMsg === "getPhoneNumber:ok"){
        if(e.detail.code){
          post('/common/xcx/phone',{code:e.detail.code}).then(res=> {
            const phone = res && res.phone ? res.phone : '';
            const validPhone = /^1[3-9]\d{9}$/.test(phone);
            this.setData({ phone, validPhone });
            this.checkSubmit();
          })
      }
      }
        
    },

    // Code
    onCodeInput(e) {
      this.setData({ code: e.detail.value });
      this.checkSubmit();
    },

    // Email
    onEmailInput(e) {
      this.setData({ email: e.detail.value });
    },

    sendCode() {
      if (this.data.counting || !this.data.validPhone) return;
      
      // Mock sending code
      // wx.showToast({ title: '验证码: 123456', icon: 'none' });

      post('/common/sms',{mobile:this.data.phone})

      this.setData({ counting: true, count: 60 });
      this.timer = setInterval(() => {
        if (this.data.count <= 1) {
          clearInterval(this.timer);
          this.setData({ counting: false, count: 60 });
        } else {
          this.setData({ count: this.data.count - 1 });
        }
      }, 1000);
    },

    checkSubmit() {
      // C-P0-3 修复: 恢复实际校验逻辑, 不再硬编码 true
      const { avatarUrl, nickname, validPhone } = this.data;
      const canSubmit = !!(avatarUrl && nickname && validPhone);
      this.setData({ canSubmit });
    },

    onSubmit() {
      if (!this.data.canSubmit) return;
      
      const { phone, code, avatarUrl, nickname, email } = this.data;
      
      // // Verify code
      // if (!Auth.verifyCode(phone, code)) {
      //   wx.showToast({ title: '验证码错误', icon: 'error' });
      //   return;
      // }
      if(avatarUrl == null || avatarUrl == '' || avatarUrl.length == 0){
        wx.showToast({ title: '头像不能为空', icon: 'error' });
        return;
      }
      if(nickname == null || nickname == '' || nickname.length == 0){
        wx.showToast({ title: '昵称不能为空', icon: 'error' });
        return;
      }
      if(phone == null || phone == '' || phone.length == 0){
        wx.showToast({ title: '手机号码不能为空', icon: 'error' });
        return;
      }
      const params = {
        avatar:avatarUrl,
        name: nickname,
        mobile:phone,
        email,
        code
      };
      post('/member/register',params).then(res => {
        wx.showToast({ title: '绑定成功', icon: 'success' });
        this.setData({ showModal: false });
        app.globalData.isAuthModalShow = false;
        this.triggerEvent('modalAuthClose');
      })  
    }
  },

  detached() {
    if (this.timer) clearInterval(this.timer);
  }
})