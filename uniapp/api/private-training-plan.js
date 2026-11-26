import Request from '@/common/utils/request';

async function post(action, params) {
  Request.isLogin = true;
  const res = await Request.post('/privateTrainingPlan/' + action, params);
  const body = res.data || {};
  if (body.code !== 1) throw new Error(body.msg || '训练计划请求失败');
  return body.data;
}

export const getTrainingPlan = appointmentId => post('detail', { appointmentId });
export const saveTrainingPlan = params => post('save', params);
