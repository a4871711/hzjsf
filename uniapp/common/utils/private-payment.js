export function requestWechatPay(params) {
	return new Promise((resolve, reject) => {
		if (!params || !params.timeStamp || !params.nonceStr || !params.package || !params.paySign) {
			reject(new Error('微信支付参数不完整'));
			return;
		}
		uni.requestPayment({
			appId: params.appId,
			timeStamp: params.timeStamp,
			nonceStr: params.nonceStr,
			package: params.package,
			signType: params.signType,
			paySign: params.paySign,
			success: resolve,
			fail: reject
		});
	});
}
