<template>
	<view>
		<template v-if="props.layout == 'top'">
			<view class="form-item_top form-item" :class="{border: props.border}">
				<view class="top-label" :class="{bold: props.bold}">
					{{props.label}}
					<text v-if="props.colon">：</text>
				</view>
				<slot></slot>
			</view>
		</template>
		<template v-if="props.layout == 'left'">
			<view class="form-item-left form-item" :class="{border: props.border}">
				<view class="left-label" :class="{bold: props.bold}">
					{{props.label}}
					<text v-if="props.colon">：</text>
				</view>
				<slot></slot>
			</view>
		</template>
		<template v-if="props.layout == 'right'">
			<view class="form-item-right form-item" :class="{border: props.border}">
				<view class="right-label" :class="{bold: props.bold}">
					{{props.label}}
					<text v-if="props.colon">：</text>
				</view>
				<slot></slot>
			</view>
		</template>
	</view>
</template>

<script setup>
	const props = defineProps({
		layout: { type: String, default: 'top' },
		label: { type: String, default: '默认标题' },
		bold: { type: Boolean, default: false },
		colon: { type: Boolean, default: true },
		border: { type: Boolean, default: true }
	})
</script>

<style lang="less" scoped>
	.bold{
		font-weight: bold;
	}
	
	.border{
		border-bottom: 1rpx solid #EEEEEE;
	}
	
	.top-label{
		margin-bottom: 32rpx;
	}
	
	.form-item-left{
		display: flex;
		
		.left-label{
			text-align: left;
		}
	}
	
	.form-item-right{
		display: flex;
		
		.right-label{
			text-align: right;
		}
	}
	
	.form-item{
		padding: 36rpx 0;
		font-size: 30rpx;
		justify-content: space-between;
	}
</style>