import request from "./request"
import HOST from './config.js'

export const verifyCode = (data) => {
	return `${HOST}/captcha.jpg?t=${data}`
}

export const login = (data) => {
	return request({ method: 'post', url: '/sys/prologin', data }, false)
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