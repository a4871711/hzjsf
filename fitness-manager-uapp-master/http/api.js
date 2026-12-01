import request from "./request"
import HOST from './config.js'

export const verifyCode = (data) => {
	return `${HOST}/captcha.jpg?t=${data}`
}

export const login = (data) => {
	return request({ method: 'post', url: '/sys/prologin', data, toastOnNeg99: true }, false)
}

export const sendCode = (phone) => {
	return request({ method: 'post', url: '/api/userInfo/sendCodeV2?phone=' + phone })
}

export const getStatistic = (data) => {
	return request({ method: 'get', url: '/sys/store/cardStats', data })
}

export const getStoreList = (data) => {
	return request({ method: 'get', url: '/sys/store/list', data })
}

export const getCouponList = (data) => {
	return request({ method: 'post', url: '/sys/sysCoupon/list', data, header: { 'Content-Type': 'application/json' } })
}

export const getUserList = (data) => {
	return request({ method: 'get', url: '/sys/user/appList', data })
}

export const sendCoupon = (data) => {
	return request({ method: 'get', url: '/sys/user/sendSysCoupon', data })
}

export const modifyPassword = (data) => {
	return request({ method: 'post', url: '/sys/forgetPassword', data })
}

export const getAgreement = (data) => {
	return request({ method: 'get', url: '/api/share/queryProtocol', data })
}

export const getTicket = (data) => {
	return request({ method: 'get', url: '/sys/store/cardCountStats', data })
}

export const getUserStatistic = (data) => {
	return request({ method: 'get', url: '/sys/user/userStats', data })
}

export const getEnvList = (data) => {
	return request({ method: 'get', url: '/sys/menu/myList', data })
}

// 管理端全渠道营收统计总览
export const getManagerOverview = (data, needLoading = true) => {
	return request({ method: 'get', url: '/sys/managerStats/overview', data }, true, needLoading)
}

// 管理端全渠道交易明细分页
export const getManagerTransactions = (data, needLoading = true) => {
	return request({ method: 'get', url: '/sys/managerStats/transactions', data }, true, needLoading)
}

// 私教预约列表及统计
export const getPrivateAppointmentList = (data, needLoading = true) => {
	return request({ method: 'get', url: '/sys/privateAppointment/list', data }, true, needLoading)
}

// 私教教练列表（按门店筛选）
export const getPrivateCoaches = (data, needLoading = false) => {
	return request({ method: 'get', url: '/sys/privateAppointment/coaches', data }, true, needLoading)
}

// 代预约会员候选（支持空 keyword 返回最近 20 名有可用课包会员）
export const getPtMemberOptions = (data, needLoading = false) => {
	return request({ method: 'get', url: '/sys/privateAppointment/memberOptions', data }, true, needLoading)
}

// 代预约商品候选
export const getPtProductOptions = (data, needLoading = false) => {
	return request({ method: 'get', url: '/sys/privateAppointment/productOptions', data }, true, needLoading)
}

// 代预约上课门店候选
export const getPtBookingStores = (data, needLoading = false) => {
	return request({ method: 'get', url: '/sys/privateAppointment/bookingStores', data }, true, needLoading)
}

// 代预约可约时段
export const getPtAvailableSlots = (data, needLoading = true) => {
	return request({ method: 'get', url: '/sys/privateAppointment/availableSlots', data }, true, needLoading)
}

// 帮教练代预约提交
export const submitCoachBook = (data) => {
	return request({
		method: 'post',
		url: '/sys/privateAppointment/coachBook',
		data,
		header: { 'Content-Type': 'application/json' },
		toastOnNeg99: true
	})
}
