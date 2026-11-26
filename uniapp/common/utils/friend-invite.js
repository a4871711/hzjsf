// 分享归因在进入小程序时保存，登录入口变化不会丢失邀请参数。
export function rememberFriendInvite(code) {
  if (!/^[a-f0-9]{32}$/.test(code || '') || uni.getStorageSync('token')) return;
  uni.setStorageSync('friendInvitePending', { code, savedAt: Date.now() });
}
