<template>
	<view class="picker">
		<template>
			<view class="picker-top" v-show="props.showDate">
				<view class="picker-type">
					<view class="type-item" v-for="(item, index) in typeList" :key="index" @click="dateChange(index, item)" 
					:class="{'active-type': index == indexObj['dateIndex']}">
						<view class="label">{{item.label}}</view>
						<view class="date-line" v-if="index != indexObj['dateIndex'] - 1 && item.line"></view>
					</view>
				</view>
			</view>
			<view class="picker-step" v-if="props.showTime">
				<uv-icon name="arrow-left" color="#666" size="18" @click="minus"></uv-icon>
				<view class="time-content" v-if="dateType != 'custom'">{{time}}</view>
				<view class="time-content" v-else>
					<text>{{timeObj['start'] || '---'}}</text>
					至
					<text>{{timeObj['end'] || '---'}}</text>
				</view>
				<uv-icon name="arrow-right" color="#666" size="18" @click="add"></uv-icon>
			</view>
		</template>
		<view class="custom-list">
			<template class="" v-for="(item, index) in props.customList" :key="index">
				<view class="list-item" @click="customChange(index, item)" v-if="item.show">
					<view class="custom-label">{{item.label}}</view>
					<view class="custom-line" v-if="index == indexObj['customIndex']"/>
				</view>
			</template>
		</view>
		
		<uv-calendars ref="calendars" @confirm="confirm" mode="range" startDate="2020-01-01" :endDate="timeObj['maxDate']"/>
	</view>
</template>

<script setup>
	import { ref } from 'vue';
	import dayjs from 'dayjs'

	const props = defineProps({
		date: { type: String, default: '' },
		hasCustom: { type: Boolean, default: true },
		customList: { type: Array, default: [] },
		format: { type: String, default: 'YYYY-MM-DD 00:00:00' },
		showDate: { type: Boolean, default: true },
		showTime: { type: Boolean, default: true }
	})
	
	const emit = defineEmits([ 'update:date', 'change', 'onCustomChange'])
	
	const timeFormat = ref('YYYY-MM-DD')
	const time = ref(dayjs(props.date).format(timeFormat.value))

	const typeList = [
		{ label: '日', value: 'day', line: true },
		{ label: '月', value: 'month', line: true },
		{ label: '年', value: 'year', line: true },
		{ label: '自定义', value: 'custom', line: false }
	]
	
	const indexObj = ref({
		dateIndex: 0,
		customIndex: 0
	})
	
	const dateType = ref('day')
	const calendars = ref()
	const timeObj = ref({
		start: null,
		end: null,
		maxDate: dayjs().format(props.format)
	})
	
	try{
		props.customList.forEach((v, i) => {
			if(v.show) throw({item: v, index: i})
		})
	}catch(e) {
		indexObj.value['customIndex'] = e.index
		emit('onCustomChange', e.item)
	}
	
	function dateChange(index, item) {
		indexObj.value['dateIndex'] = index
		dateType.value = item['value']
		
		if(props.date.indexOf('_') > 1) {
			emit('update:date', timeObj.value['maxDate'])
		}
		
		if(item['value'] == 'custom') {
			calendars.value.open()
		}
		
		
		if(item.value == 'day') {
			timeFormat.value = 'YYYY-MM-DD'
			
		}else if(item.value == 'month') {
			timeFormat.value = 'YYYY-MM'
			
		}else if(item.value == 'year') {
			timeFormat.value = 'YYYY'
			
		}
		
		if(item.value != 'custom') {
			time.value = dayjs().startOf(item.value).format(timeFormat.value)
			emit('update:date', dayjs().startOf(item.value).format(props.format))
			
			emit('change', {s: dayjs().startOf(item.value).format(props.format), 
			e: dayjs().endOf(item.value).format(`${props.format.split(' ')[0]} 23:59:59`)})
		}
		
		
	}
	
	function customChange(index, item) {
		indexObj.value['customIndex'] = index
		emit('onCustomChange', item)
	}
	
	function minus() {
		time.value = dayjs(time.value).subtract(1, dateType.value).format(timeFormat.value)
		let s, e = ''
		s = dayjs(props.date).subtract(1, dateType.value).startOf(dateType.value).format(props.format)
		e = dayjs(props.date).subtract(1, dateType.value).endOf(dateType.value).format('YYYY-MM-DD 23:59:59')
		
		console.log(s, e, 'minus-------')
		
		emit('update:date', s)
		
		emit('change', {s, e})
	}
	
	function add() {
		if (dayjs(props.date).$M + 1 == dayjs().$M + 1 && dayjs(props.date)
			.$D >= dayjs().$D) {
			return uni.showToast({
				title: '日期数不能大于今天',
				duration: 2000,
				icon: 'none'
			});
		}
		
		time.value = dayjs(time.value).add(1, dateType.value).format(timeFormat.value)
		
		let s, e = ''
		s = dayjs(props.date).add(1, dateType.value).startOf(dateType.value).format(props.format)
		e = dayjs(props.date).add(1, dateType.value).endOf(dateType.value).format('YYYY-MM-DD 23:59:59')
		
		console.log(s, e, 'add-------')
		
		emit('update:date', s)
		
		emit('change', {s, e})
	}
	
	function confirm(e) {
		timeObj.value['start'] = e.range['before']
		timeObj.value['end'] = e.range['after']
		emit('update:date', `${timeObj.value['start']} 00:00:00_${timeObj.value['end']} 23:59:59`)
		emit('change', `${timeObj.value['start']} 00:00:00_${timeObj.value['end']} 23:59:59`)
	}
</script>

<style lang="less" scoped>
	.picker-type{
		color: #E95624;
		display: flex;
		align-items: center;
		font-size: 28rpx;
		text-align: center;
		justify-content: center;
		border-radius: 5rpx;
	}
	
	.type-item{
		width: 160rpx;
		height: 78rpx;
		line-height: 78rpx;
		position: relative;
		background: #FAEEE8;
	}
	
	.date-line{
		height: 46rpx;
		width: 2rpx;
		background: #E95624;
		position: absolute;
		right: 0;
		top: 50%;
		transform: translate(-50%, -50%);
	}
	
	.active-type{
		color: #fff;
		background: #E95624;
		border-radius: 5rpx;
	}
	
	.picker-step{
		display: flex;
		align-items: center;
		justify-content: center;
		margin-top: 46rpx;
		padding: 0 40rpx;
	}
	
	.time-content{
		margin: 0 auto;
	}
	
	.custom-list{
		margin-top: 72rpx;
		display: flex;
		justify-content: space-around;
		border-bottom: 1rpx solid #EEEEEE;
	}
	
	.list-item{
		display: flex;
		flex-direction: column;
		align-items: center;
	}
	
	.custom-line{
		width: 48rpx;
		height: 4rpx;
		background: #E95624;
		border-radius: 2rpx;
		margin-top: 30rpx;
	}
</style>