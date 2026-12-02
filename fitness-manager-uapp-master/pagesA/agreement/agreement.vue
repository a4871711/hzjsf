<template>
	<view v-html="content"></view>
</template>

<script setup>
	import { ref } from 'vue';
	import { onLoad } from '@dcloudio/uni-app'
	import { getAgreement } from '@/http/api.js'

	const content = ref('')
	
	onLoad(op => {
		uni.setNavigationBarTitle({
			title: decodeURIComponent(op.title)
		})
		
		getAgreement({type: op.type}).then(res => {
			content.value = res
		}).catch(() => {})
	})
</script>

<style>
</style>