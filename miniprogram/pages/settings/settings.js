const { request, get, post } = require('../../utils/request.js');
const app = getApp();
const api = require('../../utils/api.js');


Page({
  data: {
    userInfo: {}
  },
  onLoad() {
    this.initData();
  },
  onReady(){
    this.initData();
  },
   initData(){
     post(api.MEMBER_INFO_URL,{}).then(res => {
      this.setData({userInfo:res});
      console.log(this.data.userInfo);
    })
  },
  // onChooseAvatar(e) {
  //   const { avatarUrl } = e.detail;
  //   this.setData({ 'userInfo.avatarUrl': avatarUrl });
  // },
  onChooseAvatar(e) {
    const { avatarUrl } = e.detail;
    this.uploadAvatar(avatarUrl);
  },

   // 选择头像
   async uploadAvatar(avatarUrl) {
    await wx.uploadFile({
      url:app.globalData.baseUrl+api.COMMON_UPLOAD,
      header:{
        'App-id':app.globalData.appId,
        'token':app.globalData.token || ""
      },
      filePath: avatarUrl,
      name: 'file',
      formData: { },
      // 上传成功
      success: (res) => {
        var obj = JSON.parse(res.data);
        if(obj.code == 200){
          this.setData({ 'userInfo.avatarUrl': obj.url });
           wx.hideLoading();
           wx.showToast({ title: '上传成功', icon: 'success' });
           // C-P0-5 修复: 移除不存在的 this.checkSubmit() 调用
        }else{

           wx.hideLoading();
           wx.showToast({ title: '上传失败', icon: 'error' });
        }
      }
    })
  },

  onNicknameChange(e) {
    const nickName = e.detail.value;
    this.setData({ 'userInfo.nickName': nickName });
  },
  onNicknameInput(e) {
    this.setData({ 'userInfo.nickName': e.detail.value });
  },
  onContactPhoneInput(e) {
    this.setData({ 'userInfo.contactPhone': e.detail.value });
  },
  onEmailInput(e) {
    this.setData({ 'userInfo.email': e.detail.value });
  },
  saveInfo() {
   
    if (!this.data.userInfo.nickName) {
        wx.showToast({ title: '昵称不能为空', icon: 'none' });
        return;
    }

    var params = {
      name:this.data.userInfo.nickName,
      avatar:this.data.userInfo.avatarUrl,
      email:this.data.userInfo.email,
      phone:this.data.userInfo.contactPhone
    }

    post(api.MEMBER_UPDATE_URL, params).then(res => {
      wx.showToast({ title: '保存成功', icon: 'success' });
      setTimeout(() => wx.navigateBack(), 1500);
    })
  
   
  }
})