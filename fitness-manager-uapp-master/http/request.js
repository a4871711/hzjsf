import HOST from './config.js'

const header = {
	'Content-Type': 'application/x-www-form-urlencoded; charset=utf-8'
}
export default (param, needToken = true, needLoading = true) => {
	return new Promise((resolve, reject) => {
		
		if(param['header']) {
			Object.assign(header, param['header'])
		}

		if(needToken) {
			header['X-Token'] = uni.getStorageSync('token')
		}
		
		if(needLoading) {
			uni.showLoading()
		}

		uni.request({
			url: HOST + param.url, //仅为示例，并非真实接口地址。
			method: param.method,
			data: param.data,
			header: header,
			withCredentials: true,
			success: (res) => {

				uni.hideLoading()

				if (res.data.code == 401) {
					uni.showToast({
						title: '登录超时，请重新登录',
						icon: 'none'
					})

					setTimeout(() => {
						uni.navigateTo({
							url: '/pages/login/login'
						})
					}, 1500)

					return reject(res.data)
				}

				if (res.data.code < 0 || res.data.code >= 400) {
					
					if(res.data.code != -99) {
						uni.showToast({
							icon: 'none',
							title: res.data.message || res.data.msg
						})
					}
					

					return reject(res.data)
				}
				
				if(Object.keys(res.data).includes('total')) {
					res.data['data'] = {
						total: res.data['total'],
						data: res.data['data']
					}
				}
				
				if(Object.keys(res.data).includes('coupon')) {
					res['data']['data'] = {
						coupon: res.data['coupon'],
						data: res.data.data,
					}
					
				}

				return resolve(res.data.data || res.data.page || res.data.menuList)
			},

			fail: err => {
				uni.hideLoading()
				reject(err)
			}
		})
	})
}