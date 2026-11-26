const toolTip = {
	toastFunc(type, title, mask = true) {
		return uni.showToast({
			icon: type,
			duration: 2000,
			title,
			mask,
		})
	},

	success(title) {
		return toolTip.toastFunc('success', title)
	},

	error(title) {
		return toolTip.toastFunc('error', title)
	},

	message(title) {
		return toolTip.toastFunc('none', title)
	}
}

export default toolTip