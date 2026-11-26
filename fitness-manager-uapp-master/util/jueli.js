export const checkEnv = (envName) => {
	let envList = uni.getStorageSync('envList') ? uni.getStorageSync('envList') : []
	
	if(envList.length == 1 && envList[0] == '') {
		return false
	}else if(typeof envName == 'string') {
		let result = envList.filter(res => {
		   return envName.split(',').some(item => res && new Set(res.perms.split(',')).has(item))
		}).length > 0
		
		return result
		
	}else if(!envName) {
		let result = false
		for(let i = 0; i < envList.length; i++) {
			if(envList[i] == '' || envList[i]['perms'] != '') result = true
		}
		
		return result
	}else if(envName instanceof Array) {
		let result = envList.filter(res => {
		   return envName.some(item => res && new Set(res.perms.split(',')).has(item))
		}).length > 0
		
		return result
	}
}