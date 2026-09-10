<template>
	<view class="courses-page">
		<view class="member-card" v-if="member">
			<image :src="member.headImgUrl || '/static/image/my_img.png'" mode="aspectFill" />
			<view class="member-main">
				<view class="member-name">{{ member.memberName || '未命名会员' }}</view>
				<view class="member-meta">ID {{ member.memberId }}<text v-if="member.memberMobile"> · {{ member.memberMobile }}</text></view>
			</view>
		</view>

		<view class="summary-card" v-if="member">
			<view><text>{{ Number(member.benefitCount || 0) }}</text><text>全部课程</text></view>
			<view><text>{{ Number(member.activeBenefitCount || 0) }}</text><text>有效权益</text></view>
			<view><text class="orange">{{ Number(member.remainingLessons || 0) }}</text><text>剩余课时</text></view>
			<view><text>{{ Number(member.frozenLessons || 0) }}</text><text>已约课时</text></view>
		</view>

		<view class="section-title" v-if="member">课程权益（{{ benefits.length }}）</view>
		<view class="benefit-card" v-for="benefit in benefits" :key="benefit.benefitId">
			<view class="benefit-head">
				<text class="product-name">{{ benefit.productName || '私教课程' }}</text>
				<text class="benefit-status" :class="'status-' + benefitStatusClass(benefit)">
					{{ benefitStatusText(benefit) }}
				</text>
			</view>
			<view class="benefit-meta">{{ benefit.storeName || '未配置门店' }} · {{ expireText(benefit.expireAt) }}</view>
			<view class="pause-tip" v-if="Number(benefit.status) === 5">该权益正在请假，结束后有效期自动顺延</view>
			<view class="benefit-metrics">
				<view><text>{{ Number(benefit.totalLessons || 0) }}</text><text>总课时</text></view>
				<view><text class="orange">{{ Number(benefit.remainingLessons || 0) }}</text><text>剩余</text></view>
				<view><text>{{ Number(benefit.frozenLessons || 0) }}</text><text>已预约</text></view>
				<view><text>{{ Number(benefit.usedLessons || 0) }}</text><text>已使用</text></view>
			</view>
			<view class="benefit-no">权益编号 {{ benefit.benefitNo || '-' }}</view>
		</view>

		<view class="empty" v-if="loaded && !member">未找到该会员，或该会员已不属于当前教练</view>
		<view class="empty" v-else-if="loaded && member && !benefits.length">该会员暂无课程权益</view>
		<view class="loading" v-if="loading">加载中...</view>
	</view>
</template>

<script>
	import { getPrivateCoachMembers } from '@/api/private-training.js'

	export default {
		data() {
			return {
				memberId: 0,
				member: null,
				benefits: [],
				loading: false,
				loaded: false
			}
		},
		onLoad(options) {
			this.memberId = Number(options && options.memberId || 0);
			if (!Number.isInteger(this.memberId) || this.memberId <= 0) {
				uni.showToast({ title: '会员参数不正确', icon: 'none' });
				return;
			}
			this.loadMemberCourses();
		},
		onPullDownRefresh() {
			this.loadMemberCourses(() => uni.stopPullDownRefresh());
		},
		methods: {
			loadMemberCourses(done) {
				if (!this.memberId || this.loading) {
					done && done();
					return;
				}
				this.loading = true;
				getPrivateCoachMembers({ memberId: this.memberId, page: 1, limit: 1 }).then(res => {
					const data = res.data || {};
					const list = data.list || [];
					this.member = list.length ? list[0] : null;
					this.benefits = this.member && Array.isArray(this.member.benefits) ? this.member.benefits : [];
				}).catch(e => {
					this.member = null;
					this.benefits = [];
					this.config.Toast((e && e.message) || '会员课程加载失败');
				}).then(() => {
					this.loaded = true;
					this.loading = false;
					done && done();
				});
			},
			benefitStatusText(item) {
                if (Number(item.activationPending) === 1) return '待生效';
				if (Number(item.status) === 1 && this.isExpired(item.expireAt)) return '已过期';
				return ({ 1: '生效中', 2: '已用完', 3: '已过期', 4: '已退款', 5: '请假中' })[Number(item.status)] || '未知状态';
			},
			benefitStatusClass(item) {
				if (Number(item.status) === 5) return 'paused';
				if (Number(item.status) === 1 && !this.isExpired(item.expireAt)) return 'active';
				if (Number(item.status) === 4) return 'refunded';
				return 'inactive';
			},
			isExpired(value) {
				if (!value) return false;
				const date = new Date(typeof value === 'string' ? value.replace(/-/g, '/') : value);
				return !isNaN(date.getTime()) && date.getTime() <= Date.now();
			},
			expireText(value) {
				if (!value) return '长期有效';
				const date = new Date(typeof value === 'string' ? value.replace(/-/g, '/') : value);
				if (isNaN(date.getTime())) return '有效期 ' + value;
				const pad = n => n < 10 ? '0' + n : '' + n;
				return '有效期至 ' + date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F4F4F6; }
	.courses-page { min-height: 100vh; padding: 24rpx; background: #F4F4F6; box-sizing: border-box; }
	.member-card { display: flex; padding: 28rpx; align-items: center; background: #FFF; border-radius: 22rpx; }
	.member-card image { width: 92rpx; height: 92rpx; flex: 0 0 auto; border-radius: 50%; }
	.member-main { min-width: 0; margin-left: 22rpx; flex: 1; }
	.member-name { color: #24252A; font-size: 31rpx; font-weight: 900; }
	.member-meta { margin-top: 10rpx; color: #96979D; font-size: 22rpx; }
	.summary-card { display: flex; margin-top: 20rpx; padding: 23rpx 8rpx; background: #FFF; border-radius: 20rpx; }
	.summary-card view { display: flex; min-width: 0; flex: 1; flex-direction: column; align-items: center; }
	.summary-card text:first-child { color: #24252A; font-size: 30rpx; font-weight: 900; }
	.summary-card text:first-child.orange { color: #FF5617; }
	.summary-card text:last-child { margin-top: 6rpx; color: #9B9CA2; font-size: 19rpx; }
	.section-title { padding: 30rpx 6rpx 16rpx; color: #27282D; font-size: 28rpx; font-weight: 900; }
	.benefit-card { margin-bottom: 20rpx; padding: 26rpx; background: #FFF; border-radius: 20rpx; }
	.benefit-head { display: flex; align-items: center; }
	.product-name { overflow: hidden; min-width: 0; flex: 1; color: #25262B; font-size: 28rpx; font-weight: 900; text-overflow: ellipsis; white-space: nowrap; }
	.benefit-status { margin-left: 16rpx; padding: 6rpx 13rpx; border-radius: 15rpx; font-size: 19rpx; }
	.status-active { color: #168F56; background: #E8F7EF; }
	.status-paused { color: #3178C6; background: #EAF3FF; }
	.status-inactive { color: #888A91; background: #EBECEF; }
	.status-refunded { color: #D85B52; background: #FCECEA; }
	.benefit-meta { margin-top: 12rpx; color: #8E8F96; font-size: 21rpx; }
	.pause-tip { margin-top: 14rpx; padding: 13rpx 16rpx; color: #3178C6; background: #F0F6FF; border-radius: 12rpx; font-size: 20rpx; }
	.benefit-metrics { display: flex; margin-top: 22rpx; padding: 20rpx 0; background: #F8F8F9; border-radius: 15rpx; }
	.benefit-metrics view { display: flex; min-width: 0; flex: 1; flex-direction: column; align-items: center; }
	.benefit-metrics text:first-child { color: #292A2F; font-size: 27rpx; font-weight: 900; }
	.benefit-metrics text:first-child.orange { color: #FF5617; }
	.benefit-metrics text:last-child { margin-top: 5rpx; color: #A1A2A8; font-size: 18rpx; }
	.benefit-no { margin-top: 16rpx; color: #B0B1B7; font-size: 18rpx; }
	.empty { margin-top: 160rpx; color: #999; text-align: center; font-size: 24rpx; }
	.loading { padding: 80rpx 0; color: #999; text-align: center; font-size: 23rpx; }
</style>
