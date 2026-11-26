import Request from '@/common/utils/request';

async function post(url, params, isLogin) {
	Request.isLogin = isLogin;
	const res = await Request.post(url, params || {});
	const body = res.data || {};
	if (body.code === 1) {
		return body;
	}
	const error = new Error(body.msg || '请求失败');
	error.code = body.code;
	return Promise.reject(error);
}

// 公开商品浏览
export function getPrivateProductList(params = {}) {
	return post('/ptProduct/list', params, false);
}

export function getPrivateProductCategories(params = {}) {
	return post('/ptProduct/categories', params, false);
}

export function getPrivateProductTypes(params = {}) {
	return post('/ptProduct/types', params, false);
}

export function getPrivateProductDetail(params = {}) {
	return post('/ptProduct/detail', params, false);
}

export function getPrivateProductStores(params = {}) {
	return post('/ptProduct/stores', params, false);
}

// 公开门店私教展示，storeId 为 store_address.storeAddrId。
export function getStorePrivateCoaches(params = {}) {
	return post('/coach/listByStore', params, false);
}

// 公开私教资料详情；后端按门店校验归属，不提供预约能力。
export function getStorePrivateCoachDetail(params = {}) {
	return post('/coach/detail', params, false);
}

export function getPrivateCoachComments(params = {}) {
    return post('/coach/comments', params, false);
}

// 商品未指定教练时，后端会返回适用门店内所有符合预约条件的教练
export function getProductBookableCoaches(params = {}) {
	return post('/coach/listByProduct', params, false);
}

// 公开浏览教练可约时段，不创建预约。
export function getCoachAvailableSlots(params = {}) {
	return post('/coach/availableSlots', params, false);
}

// 私教下单与订单
export function quotePrivateOrder(params = {}) {
	return post('/privateOrder/quote', params, true);
}

export function createPrivateOrder(params = {}) {
	return post('/privateOrder/create', params, true);
}

export function repayPrivateOrder(params = {}) {
	return post('/privateOrder/repay', params, true);
}

export function confirmPrivateOrderWechatPay(params = {}) {
	return post('/privateOrder/confirmWechatPay', params, true);
}

export function cancelPrivateOrder(params = {}) {
	return post('/privateOrder/cancel', params, true);
}

export function getPrivateOrders(params = {}) {
	return post('/privateOrder/myOrders', params, true);
}

export function getPrivateOrderDetail(params = {}) {
	return post('/privateOrder/detail', params, true);
}

export function getPrivateBenefits(params = {}) {
	return post('/privateOrder/myBenefits', params, true);
}

// 私教课程按期续费：查看各期记录、主动支付当前期。
export function getPrivateInstallmentDetail(params = {}) {
	return post('/ptInstallment/detail', params, true);
}

export function payPrivateInstallmentBill(params = {}) {
	return post('/ptInstallment/payBill', params, true);
}

// 私教营销券（与旧 coupon 体系分开）
export function getUsablePrivateCoupons(params = {}) {
	return post('/mkCoupon/usableForOrder', params, true);
}

// 私教预约
export function getPrivateCoaches(params = {}) {
	return post('/privateAppointment/coaches', params, true);
}

export function getPrivateAppointmentStores(params = {}) {
	return post('/privateAppointment/stores', params, true);
}

export function getPrivateSlots(params = {}) {
	return post('/privateAppointment/slots', params, true);
}

export function bookPrivateAppointment(params = {}) {
	return post('/privateAppointment/book', params, true);
}

export function cancelPrivateAppointment(params = {}) {
	return post('/privateAppointment/cancel', params, true);
}

export function getPrivateAppointments(params = {}) {
	return post('/privateAppointment/myList', params, true);
}

// 教练工作台：后端根据登录 token 反查绑定教练，不接受客户端 coachId
export function getPrivateCoachWorkbench(params = {}) {
	return post('/privateAppointment/coachWorkbench', params, true);
}

// 普通私教服务会员：后端按 token 绑定教练及会员权益 coach_id 过滤
export function getPrivateCoachMembers(params = {}) {
	return post('/privateCoachCenter/members', params, true);
}

// 教练专属会员称呼：只作用于当前教练负责的会员，留空可恢复真实昵称
export function updatePrivateCoachMemberAlias(params = {}) {
	return post('/privateCoachCenter/memberAlias', params, true);
}

// 教练固定周排班：与后台 /sys/schedule 共用 pt_coach_schedule 和业务校验
export function getPrivateCoachSchedules(params = {}) {
	return post('/privateCoachSchedule/list', params, true);
}

export function getPrivateCoachSignCode(params = {}) {
	return post('/privateCoachSchedule/signCode', params, true);
}

export function savePrivateCoachSchedule(params = {}) {
	return post('/privateCoachSchedule/save', params, true);
}

export function updatePrivateCoachSchedule(params = {}) {
	return post('/privateCoachSchedule/update', params, true);
}

export function changePrivateCoachScheduleEnabled(params = {}) {
	return post('/privateCoachSchedule/changeEnabled', params, true);
}

export function deletePrivateCoachSchedule(params = {}) {
	return post('/privateCoachSchedule/delete', params, true);
}

// 教练端“我的”：资料和收入均按登录 token 反查绑定教练
export function getPrivateCoachMine(params = {}) {
	return post('/privateCoachCenter/mine', params, true);
}

export function updatePrivateCoachProfile(params = {}) {
	return post('/privateCoachCenter/updateProfile', params, true);
}

export function getPrivateCoachIncomeList(params = {}) {
	return post('/privateCoachCenter/incomeList', params, true);
}

export function getPrivateCoachWithdrawalList(params = {}) {
	return post('/privateCoachCenter/withdrawalList', params, true);
}

export function applyPrivateCoachWithdrawal(params = {}) {
	return post('/privateCoachCenter/withdrawalApply', params, true);
}

// 自由教练/伴练赠课：身份与教练类型始终由后端根据 token 绑定关系判断
export function getGiftablePrivateBenefits(params = {}) {
	return post('/privateCoachGift/giftableBenefits', params, true);
}

export function lookupPrivateGiftMember(params = {}) {
	return post('/privateCoachGift/memberLookup', params, true);
}

export function giftPrivateLessons(params = {}) {
	return post('/privateCoachGift/gift', params, true);
}

export function getPrivateGiftHistory(params = {}) {
	return post('/privateCoachGift/history', params, true);
}

// 完课评价
export function submitPrivateComment(params = {}) {
	return post('/coachComment/submit', params, true);
}

export function getPrivateComments(params = {}) {
	return post('/coachComment/myList', params, true);
}

// 购买时的销售人选项，独立于预约授课人。
export function getProductSalespeople(params = {}) {
	return post('/coach/salesByProduct', params, false);
}

export function getCoachBookingCoaches(params = {}) {
  return post('/privateAppointment/coachCoaches', params, true);
}

export function getCoachBookingStores(params = {}) {
  return post('/privateAppointment/coachStores', params, true);
}

export function getCoachBookingSlots(params = {}) {
  return post('/privateAppointment/coachSlots', params, true);
}

export function bookPrivateForMember(params = {}) {
  return post('/privateAppointment/bookForMember', params, true);
}

export function signPrivateAppointment(params = {}) {
  return post('/privateAppointment/sign', params, true);
}

export function reclaimPrivateGift(params = {}) {
	return post('/privateCoachGift/reclaim', params, true);
}

// 仅实际授课教练可在开课前确认会员自约。
export function confirmPrivateAppointment(params = {}) {
	return post('/privateAppointment/confirmByCoach', params, true);
}

// 改签只修改本教练未来的预约时段，服务端按原预约时长检查排班和冲突。
export function reschedulePrivateAppointmentByCoach(params = {}) {
	return post('/privateAppointment/rescheduleByCoach', params, true);
}

export function cancelPrivateAppointmentByCoach(params = {}) {
	return post('/privateAppointment/cancelByCoach', params, true);
}

// 旧券明确指定的私教体验课使用入口。
export function getUsableLegacyPrivateCoupons(params = {}) {
	return post('/coupon/usableForPrivateOrder', params, true);
}
