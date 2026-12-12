<template>
	<view class="list">
		<slot name="search"></slot>
		<scroll-view lower-threshold="100" :refresher-enabled="true" :refresher-triggered="refreshState" class="scroll"
			@scrolltolower="scrollLower" :scroll-x="props.scrollX" @refresherrefresh="refresh"
			:scroll-y="props.scrollY" 
			:style="{
				height: props.height,
				...props.customStyle
		}">
			
			<template v-if="props.dataList.length > 0">
				<view :class="props.column ? 'flx_wrap' : ''" :style="{gap: props.columnGap, margin: props.margin ? props.margin : 0}">
					<slot></slot>
				</view>
			</template>
			
			
			<template v-else>
				<view  class="empty flx_center dire_col_column">
					<slot name="tip">
						<image src="./empty.png"/>
						<view>{{props.tip}}</view>
					</slot>
				</view>
			</template>
		</scroll-view>
	</view>
</template>

<script setup>
	import { onMounted, ref } from 'vue';
	import toolTip from '@/util/toast.js'

	const props = defineProps({
		queryFunc: { type: Function, default: null },
		searchData: { type: Object, default: {} },
		pageSize: { type: Number, default: 20 },
		dataList: { type: Array, default: [] },
		// refreshe: { type: Boolean, default: true },
		scrollX: { type: Boolean, default: false },
		scrollY: { type: Boolean, default: true },
		// remote: { type: Boolean, default: true },
		init: { type: Boolean, default: true },
		height: { type: String, default: '90vh' },
		customStyle: { type: Object, default: {} },
		tip: { type: String, default: '暂无数据~' },
		icon: { type: String, default: null },
		fieName: { type: [String, Boolean], default: false },
		column: { type: Boolean, default: false },
		columnGap: { type: String, default: '30rpx' },
		margin: { type: [String, Boolean], default: false }
	})

	const emit = defineEmits(['update:dataList', 'change'])

	const page = ref({
		page: 1,
		size: props.pageSize,
		limit: props.pageSize
	})
	const refreshState = ref(false)

	onMounted(() => {
		if (props.init && props.queryFunc != null) {
			queryList()
		}
	})

	function scrollLower() {
		// if(props.remote && props.queryFunc != null) {
			queryList()
		// }
	}

	function refresh() {
		refreshState.value = true
		page.value.page = 1
		emit('update:dataList', [])
		queryList()
	}

	function search() {
		page.value.page = 1
		emit('update:dataList', [])
		queryList()
	}

	function queryList() {
		const currentPage = page.value.page
		const reqParams = Object.assign({}, page.value, props.searchData)
		if (!reqParams.limit) {
			reqParams.limit = reqParams.size || props.pageSize
		}

		props.queryFunc(reqParams).then(res => {
			refreshState.value = false
			const list = (res && Array.isArray(res.list)) ? res.list : []

			if (list.length == 0){
				if (currentPage === 1) {
					emit('update:dataList', [])
					emit('change', [])
				}
				return toolTip.message(currentPage === 1 ? '暂无匹配数据~' : '没有更多数据~')
			}

			if(props.fieName) {
				list.forEach(v => {
					v[props.fieName] = false
				})
			}
			const nextList = currentPage === 1 ? list : props.dataList.concat(list)
			emit('update:dataList', nextList)
			emit('change', nextList)
			page.value.page = currentPage + 1
		}).catch(() => {
			refreshState.value = false
		})
	}

	defineExpose({ search, searchFunc: search, refresh })
</script>

<style lang="less" scoped>
	.scroll {
		& ::-webkit-scrollbar {
			width: 8rpx;
			display: none !important;
		}

		// 滚动条滑块
		& ::-webkit-scrollbar-thumb {
			background: transparent;
		}

		// 滚动条轨道
		& ::-webkit-scrollbar-track {
			background-color: transparent;
		}
	}

	.empty {
		font-size: 26rpx;
		color: #999;
		text-align: center;
		font-weight: 500;
		height: 100%;
	}

	.empty>image {
		width: 260rpx;
		height: 200rpx;
	}

	.empty>view {
		margin-top: 30rpx;
	}
</style>