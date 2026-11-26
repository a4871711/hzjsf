import Request from '@/common/utils/request';
async function post(action, params) {
    Request.isLogin = true;
    const res = await Request.post('/enterpriseCard/' + action, params || {});
    const body = res.data || {};
    if (body.code !== 1) throw new Error(body.msg || '操作失败，请重试');
    return body.data;
}
export const getEnterpriseCards = params => post('list', params);
export const getEnterpriseCard = cardId => post('detail', { cardId });
export const previewEnterpriseGift = params => post('preview', params);
export const transferEnterpriseCard = params => post('transfer', params);
