import toolTip from "./toast"


const formVerify = {
	login: [
		{ key: 'username', rule: 'notNull', message: '手机号码必填' },
		{ key: 'password', rule: 'notNull', message: '登录密码必填' }
	],
	forget: [
		{ key: 'phone', rule: /^1[3-9]\d{9}$/, message: '手机号码必填', ruleMsg: '手机号格式不正确' },
		{ key: 'code', rule: 'notNull', message: '验证码必填' },
		{ key: 'password', rule: /^(?![0-9]+$)(?![a-zA-Z]+$)[0-9A-Za-z]{8,16}$/, message: '登录密码必填', ruleMsg: '密码格式不正确' }
	]
}

function formCheck(form, originData, isEdit, noVerifyRule) {
	
	let rule = formVerify[form]

	for (let i = 0; i < rule.length; i++) {

		if (isEdit && noVerifyRule.includes(rule[i].key)) {
			continue
		}

		if (!originData[rule[i].key]) {
			toolTip.error(rule[i].message)
			return false
		}

		if (rule[i].type == 'array' && originData[rule[i].key].length == 0) {
			toolTip.error(rule[i].message)
			return false
		}

		if (rule[i].type == 'string' && originData[rule[i].key] == '') {
			toolTip.error(rule[i].message)
			return false
		}

		if (rule[i].type == 'object' && Object.keys(originData[rule[i].key]).length == 0) {
			toolTip.error(rule[i].message)
			return false
		}
		
		if(originData[rule[i].key] && rule[i].rule != 'notNull' && !rule[i].rule.test(originData[rule[i].key])) {
			toolTip.message(rule[i].ruleMsg)
			return false
		}
	}

	return true
}

export default formCheck