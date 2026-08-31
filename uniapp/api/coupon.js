import Request from '@/common/utils/request';


// 优惠券
export async function getCouponList(params = {}) {
	const res = await Request.post('/coupon/couponList', params);
	if (res.data.code === 1) {
		return res.data;
	}
	return Promise.reject(new Error(res.data.msg));
}

// 营销域可用券：productBizType=2 表示会员卡，后端会按会员卡ID、门店和金额重算。
export async function getMarketingUsableCouponList(params = {}) {
	Request.isLogin = true;
	const res = await Request.post('/mkCoupon/usableForOrder', params);
	if (res.data.code === 1) {
		return res.data;
	}
	return Promise.reject(new Error(res.data.msg));
}

// 营销域我的券：用于会员卡选券页的已使用、已过期标签页。
export async function getMarketingCouponList(params = {}) {
	Request.isLogin = true;
	const res = await Request.post('/mkCoupon/myList', params);
	if (res.data.code === 1) {
		return res.data;
	}
	return Promise.reject(new Error(res.data.msg));
}

// 美团团购
export async function getSendSysCoupon(params = {}) {
	const res = await Request.post('/coupon/sendSysCoupon', params);
	if (res.data.code === 1) {
		return res.data;
	}
	return Promise.reject(new Error(res.data.msg));
}
