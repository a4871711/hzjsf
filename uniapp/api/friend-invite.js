import Request from '@/common/utils/request';
async function call(path, data, login) {
  Request.isLogin = login;
  const result = await Request.post('/friendInvite/' + path, data || {});
  if (result.data.code !== 1) throw new Error(result.data.msg || '邀请活动加载失败');
  return result.data.data;
}
export const getInviteActivity = inviteCode => call('current', {inviteCode: inviteCode || ''}, false);
export const getMyInvitations = () => call('mine', {}, true);
export const createInviteShare = () => call('share', {}, true);
