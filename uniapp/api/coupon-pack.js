import Request from '@/common/utils/request';

async function call(path, params = {}) {
  Request.isLogin = true;
  const res = await Request.post('/couponPack/' + path, params);
  if (res.data.code === 1) return res.data.data;
  throw new Error(res.data.msg || '券包操作失败');
}

export const getCouponPacks = () => call('list');
export const getCouponPackOrders = () => call('myOrders');
export const getCouponPackPurchaseStores = () => call('purchaseStores');
export const createCouponPackOrder = (packId, purchaseStoreAddrId) => call('create', { packId, purchaseStoreAddrId });
export const payCouponPackOrder = orderNo => call('pay', { orderNo });
export const confirmCouponPackPayment = orderNo => call('confirmPayment', { orderNo });
