<template>
	<view class="picker">
		<view class="picker-top" v-show="props.showDate">
			<view class="picker-type">
				<view
					class="type-item"
					v-for="(item, index) in typeList"
					:key="item.value"
					@click="dateChange(index, item)"
					:class="{ 'active-type': index == indexObj['dateIndex'] }"
				>
					<view class="label">{{ item.label }}</view>
					<view class="date-line" v-if="index != indexObj['dateIndex'] - 1 && item.line"></view>
				</view>
			</view>
		</view>

		<view class="picker-step" v-if="props.showTime">
			<view class="step-btn" v-if="dateType != 'custom'" @click="minus">
				<uv-icon name="arrow-left" color="#666" size="18"></uv-icon>
			</view>
			<view class="time-content" v-if="dateType != 'custom'">{{ time }}</view>
			<view class="time-content custom-range" v-else @click="openCalendar">
				<text>{{ timeObj['start'] || '请选择开始日期' }}</text>
				<text style="margin: 0 10rpx;">至</text>
				<text>{{ timeObj['end'] || '结束日期' }}</text>
			</view>
			<view class="step-btn" v-if="dateType != 'custom'" @click="add">
				<uv-icon name="arrow-right" :color="canAdd ? '#666' : '#ccc'" size="18"></uv-icon>
			</view>
		</view>

		<view class="custom-list">
			<template v-for="(item, index) in props.customList" :key="item.type">
				<view class="list-item" @click="customChange(index, item)" v-if="item.show">
					<view class="custom-label" :class="{ 'active-custom-label': index == indexObj['customIndex'] }">
						{{ item.label }}
					</view>
					<view class="custom-line" v-if="index == indexObj['customIndex']" />
				</view>
			</template>
		</view>

		<uv-calendars
			ref="calendars"
			@confirm="confirm"
			mode="range"
			:allowSameDay="true"
			startDate="2020-01-01"
			:endDate="calendarEndDate"
			color="#E95624"
			confirmColor="#E95624"
		/>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'

	const props = defineProps({
		date: { type: String, default: '' },
		hasCustom: { type: Boolean, default: true },
		customList: { type: Array, default: () => [] },
		format: { type: String, default: 'YYYY-MM-DD 00:00:00' },
		showDate: { type: Boolean, default: true },
		showTime: { type: Boolean, default: true },
		allowFuture: { type: Boolean, default: false }
	})

	const emit = defineEmits(['update:date', 'change', 'onCustomChange'])

	const timeFormat = ref('YYYY-MM-DD')
	const initDay = props.date && props.date.indexOf('_') === -1 ? dayjs(props.date) : dayjs()
	const time = ref(initDay.isValid() ? initDay.format(timeFormat.value) : dayjs().format(timeFormat.value))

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
		end: null
	})

	const calendarEndDate = computed(() => {
		return props.allowFuture ? '' : dayjs().format('YYYY-MM-DD')
	})

	function getCurrentAnchor() {
		if (props.date && props.date.indexOf('_') === -1) {
			const parsed = dayjs(props.date)
			if (parsed.isValid()) return parsed
		}
		return dayjs()
	}

	const canAdd = computed(() => {
		if (dateType.value === 'custom') return false
		if (props.allowFuture) return true
		const anchor = getCurrentAnchor()
		const nextStart = anchor.add(1, dateType.value).startOf(dateType.value)
		const todayUnitStart = dayjs().startOf(dateType.value)
		return !nextStart.isAfter(todayUnitStart)
	})

	const firstVisibleIndex = props.customList.findIndex((v) => v && v.show)
	if (firstVisibleIndex > -1) {
		indexObj.value['customIndex'] = firstVisibleIndex
		emit('onCustomChange', props.customList[firstVisibleIndex])
	}

	function openCalendar() {
		if (calendars.value) {
			calendars.value.open()
		}
	}

	function dateChange(index, item) {
		indexObj.value['dateIndex'] = index
		dateType.value = item['value']

		if (item['value'] === 'custom') {
			openCalendar()
			return
		}

		if (item.value === 'day') {
			timeFormat.value = 'YYYY-MM-DD'
		} else if (item.value === 'month') {
			timeFormat.value = 'YYYY-MM'
		} else if (item.value === 'year') {
			timeFormat.value = 'YYYY'
		}

		const now = dayjs()
		const startStr = now.startOf(item.value).format(props.format)
		const endStr = now.endOf(item.value).format(`${props.format.split(' ')[0]} 23:59:59`)
		time.value = now.startOf(item.value).format(timeFormat.value)

		emit('update:date', startStr)
		emit('change', { s: startStr, e: endStr, dateText: getDateText() })
	}

	function customChange(index, item) {
		indexObj.value['customIndex'] = index
		emit('onCustomChange', item)
	}

	function minus() {
		if (dateType.value === 'custom') return
		const target = getCurrentAnchor().subtract(1, dateType.value)
		const s = target.startOf(dateType.value).format(props.format)
		const e = target.endOf(dateType.value).format('YYYY-MM-DD 23:59:59')
		time.value = target.startOf(dateType.value).format(timeFormat.value)

		emit('update:date', s)
		emit('change', { s, e, dateText: getDateText() })
	}

	function add() {
		if (dateType.value === 'custom') return

		const anchor = getCurrentAnchor()
		const target = anchor.add(1, dateType.value)

		if (!props.allowFuture) {
			const nextStart = target.startOf(dateType.value)
			const todayUnitStart = dayjs().startOf(dateType.value)
			if (nextStart.isAfter(todayUnitStart)) {
				return uni.showToast({
					title: '日期不能大于今天',
					duration: 2000,
					icon: 'none'
				})
			}
		}

		const s = target.startOf(dateType.value).format(props.format)
		const e = target.endOf(dateType.value).format('YYYY-MM-DD 23:59:59')
		time.value = target.startOf(dateType.value).format(timeFormat.value)

		emit('update:date', s)
		emit('change', { s, e, dateText: getDateText() })
	}

	function confirm(e) {
		const start = (e && e.range && e.range.before) || (e && e.fulldate) || dayjs().format('YYYY-MM-DD')
		const end = (e && e.range && e.range.after) || start
		timeObj.value['start'] = start
		timeObj.value['end'] = end
		const val = `${start} 00:00:00_${end} 23:59:59`
		emit('update:date', val)
		emit('change', val)
	}

	function getDateText() {
		if (dateType.value === 'custom') {
			if (timeObj.value.start && timeObj.value.end) {
				return timeObj.value.start === timeObj.value.end
					? timeObj.value.start
					: `${timeObj.value.start} 至 ${timeObj.value.end}`
			}
			return dayjs().format('YYYY-MM-DD')
		}
		return time.value
	}

	/**
	 * 从允许未来日期的 Tab 切回不允许未来日期的 Tab 时，若当前所选日期晚于今天，自动回落到今天
	 */
	function clampToTodayIfFuture() {
		const today = dayjs()
		if (dateType.value === 'custom') {
			if (timeObj.value.end && dayjs(timeObj.value.end).isAfter(today, 'day')) {
				dateType.value = 'day'
				indexObj.value['dateIndex'] = 0
				timeFormat.value = 'YYYY-MM-DD'
				time.value = today.format('YYYY-MM-DD')
				const s = today.format(props.format)
				const e = today.format('YYYY-MM-DD 23:59:59')
				emit('update:date', s)
				return { s, e, dateText: time.value }
			}
			return null
		}
		const anchor = getCurrentAnchor()
		if (anchor.startOf(dateType.value).isAfter(today.startOf(dateType.value))) {
			const s = today.startOf(dateType.value).format(props.format)
			const e = today.endOf(dateType.value).format('YYYY-MM-DD 23:59:59')
			time.value = today.startOf(dateType.value).format(timeFormat.value)
			emit('update:date', s)
			return { s, e, dateText: time.value }
		}
		return null
	}

	defineExpose({
		getDateText,
		clampToTodayIfFuture
	})
</script>

<style lang="less" scoped>
	.picker-type {
		color: #E95624;
		display: flex;
		align-items: center;
		font-size: 28rpx;
		text-align: center;
		justify-content: center;
		border-radius: 5rpx;
	}

	.type-item {
		width: 160rpx;
		height: 78rpx;
		line-height: 78rpx;
		position: relative;
		background: #FAEEE8;
	}

	.date-line {
		height: 46rpx;
		width: 2rpx;
		background: #E95624;
		position: absolute;
		right: 0;
		top: 50%;
		transform: translate(-50%, -50%);
	}

	.active-type {
		color: #fff;
		background: #E95624;
		border-radius: 5rpx;
	}

	.picker-step {
		display: flex;
		align-items: center;
		justify-content: center;
		margin-top: 46rpx;
		padding: 0 40rpx;
	}

	.step-btn {
		padding: 10rpx 16rpx;
	}

	.time-content {
		margin: 0 auto;
		font-size: 30rpx;
		color: #333;
	}

	.custom-range {
		color: #E95624;
		font-size: 26rpx;
	}

	.custom-list {
		margin-top: 72rpx;
		display: flex;
		justify-content: space-around;
		border-bottom: 1rpx solid #EEEEEE;
	}

	.list-item {
		display: flex;
		flex-direction: column;
		align-items: center;
		padding-bottom: 4rpx;
	}

	.custom-label {
		font-size: 28rpx;
		color: #666;
	}

	.active-custom-label {
		color: #333;
		font-weight: bold;
	}

	.custom-line {
		width: 48rpx;
		height: 4rpx;
		background: #E95624;
		border-radius: 2rpx;
		margin-top: 26rpx;
	}
</style>
