import HOST from './config.js'

const DEFAULT_CONTENT_TYPE = 'application/x-www-form-urlencoded; charset=utf-8'

let loadingCount = 0

function showReqLoading() {
	if (loadingCount === 0) {
		uni.showLoading({ title: '加载中' })
	}
	loadingCount++
}

function hideReqLoading() {
	if (loadingCount > 0) {
		loadingCount--
		if (loadingCount === 0) {
			uni.hideLoading()
		}
	}
}

function cleanQueryData(method, data) {
	if (!data || typeof data !== 'object' || Array.isArray(data)) {
		return data
	}
	if ((method || 'get').toLowerCase() !== 'get') {
		return data
	}
	const cleaned = {}
	Object.keys(data).forEach((key) => {
		const val = data[key]
		if (val !== undefined && val !== null) {
			cleaned[key] = val
		}
	})
	return cleaned
}

export default (param, needToken = true, needLoading = true) => {
	return new Promise((resolve, reject) => {
		// 每次请求构造全新 header 对象，避免 JSON POST 污染后续 GET/form 请求
		const reqHeader = {
			'Content-Type': DEFAULT_CONTENT_TYPE,
			...(param.header || {})
		}

		if (needToken) {
			const token = uni.getStorageSync('token')
			if (token) {
				reqHeader['X-Token'] = token
			}
		}

		if (needLoading) {
			showReqLoading()
		}

		uni.request({
			url: HOST + param.url,
			method: param.method,
			data: cleanQueryData(param.method, param.data),
			header: reqHeader,
			withCredentials: true,
			success: (res) => {
				if (needLoading) {
					hideReqLoading()
				}

				const body = res && res.data
				if (!body || typeof body !== 'object') {
					uni.showToast({
						title: '服务异常，请稍后重试',
						icon: 'none'
					})
					return reject(res)
				}

				if (body.code == 401) {
					uni.showToast({
						title: '登录超时，请重新登录',
						icon: 'none'
					})

					setTimeout(() => {
						uni.reLaunch({
							url: '/pages/login/login'
						})
					}, 1500)

					return reject(body)
				}

				if (body.code < 0 || body.code >= 400) {
					if (body.code != -99 || param.toastOnNeg99) {
						uni.showToast({
							icon: 'none',
							title: body.message || body.msg || '请求失败'
						})
					}
					return reject(body)
				}

				const keys = Object.keys(body)

				// 兼容老统计接口：{ data, total } / { data, coupon }
				if (keys.includes('total') && keys.includes('data')) {
					return resolve({
						total: body.total,
						data: body.data
					})
				}

				if (keys.includes('coupon') && keys.includes('data')) {
					return resolve({
						coupon: body.coupon,
						data: body.data
					})
				}

				// 兼容私教预约列表：{ page, stat }
				if (keys.includes('page') && keys.includes('stat')) {
					return resolve({
						page: body.page,
						stat: body.stat
					})
				}

				// 兼容下拉选项接口：{ list }
				if (keys.includes('list')) {
					return resolve(body.list)
				}

				// 常规数据接口：{ data }
				if (keys.includes('data')) {
					return resolve(body.data)
				}

				if (keys.includes('page')) {
					return resolve(body.page)
				}

				if (keys.includes('pages')) {
					return resolve(body.pages)
				}

				if (keys.includes('menuList')) {
					return resolve(body.menuList)
				}

				return resolve(body)
			},

			fail: (err) => {
				if (needLoading) {
					hideReqLoading()
				}
				uni.showToast({
					title: '网络异常，请检查网络连接',
					icon: 'none'
				})
				reject(err)
			}
		})
	})
}
