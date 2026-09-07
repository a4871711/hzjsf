<template>
	<view class="coach-detail-page">
		<view v-if="loaded && coach" class="detail-content">
			<view class="profile-card">
				<image v-if="coach.avatarUrl" class="profile-avatar" :src="coach.avatarUrl" mode="aspectFill"></image>
				<view v-else class="profile-avatar profile-avatar-fallback">{{ coachInitial(coach.coachName) }}</view>
				<view class="profile-main">
					<view class="profile-name">{{ coach.coachName || '教练' }}</view>
					<view class="tag-row">
						<text class="tag tag-gray">私教</text>
						<text class="tag tag-blue" v-if="coach.coachLevel">{{ coach.coachLevel }}</text>
					</view>
					<view class="coach-no" v-if="coach.coachNo">编号：{{ coach.coachNo }}</view>
				</view>
			</view>

			<view class="info-card">
				<view class="info-row">
					<text class="info-label">手机号</text>
					<text class="info-value">{{ coach.mobile || '暂无手机号' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">所属门店</text>
					<text class="info-value info-value-multi">{{ coach.storeNames || '暂无门店信息' }}</text>
				</view>
			</view>

			<view class="section-card">
				<view class="section-title">教练简介</view>
				<view class="paragraph">{{ coach.intro || '暂无教练简介' }}</view>
			</view>

			<view class="section-card" v-if="certificateImages.length">
				<view class="section-title">资质证书</view>
				<view class="certificate-grid">
					<image v-for="(url, index) in certificateImages" :key="url + index" class="certificate" :src="url"
						mode="aspectFill" @click="previewCertificates(index)"></image>
				</view>
			</view>

			<view class="booking-disabled">课程预约功能暂未开放</view>
		</view>

		<view class="loading-state" v-else-if="!loaded">教练资料加载中...</view>
		<view class="empty-state" v-else>{{ error || '暂时无法查看该教练资料' }}</view>
	</view>
</template>

<script>
	import { getStorePrivateCoachDetail } from '@/api/private-training.js'

	export default {
		data() {
			return {
				coachId: '',
				storeId: '',
				coach: null,
				loaded: false,
				error: ''
			}
		},
		computed: {
			certificateImages() {
				const raw = this.coach && this.coach.certificateUrls;
				if (Array.isArray(raw)) return raw.filter(Boolean);
				if (typeof raw !== 'string' || !raw.trim()) return [];
				try {
					const parsed = JSON.parse(raw);
					return Array.isArray(parsed) ? parsed.filter(Boolean) : [];
				} catch (e) {
					return [];
				}
			}
		},
		onLoad(options) {
			this.coachId = options.coachId || '';
			this.storeId = options.storeId || '';
			this.loadDetail();
		},
		methods: {
			loadDetail() {
				if (!this.coachId || !this.storeId) {
					this.error = '缺少教练或门店信息';
					this.loaded = true;
					return;
				}
				getStorePrivateCoachDetail({ coachId: this.coachId, storeId: this.storeId }).then((res) => {
					this.coach = res.data || null;
				}).catch((e) => {
					this.error = (e && e.message) || '教练资料加载失败';
				}).finally(() => {
					this.loaded = true;
				});
			},
			coachInitial(name) {
				return String(name || '教').slice(0, 1);
			},
			previewCertificates(index) {
				uni.previewImage({ current: this.certificateImages[index], urls: this.certificateImages });
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F5F5F7; }
	.coach-detail-page { min-height: 100vh; padding: 24rpx; background: #F5F5F7; box-sizing: border-box; }
	.detail-content { padding-bottom: 32rpx; }
	.profile-card, .info-card, .section-card { margin-bottom: 20rpx; border-radius: 22rpx; background: #FFF; box-shadow: 0 8rpx 28rpx rgba(35, 36, 42, .04); }
	.profile-card { display: flex; padding: 30rpx 26rpx; align-items: center; }
	.profile-avatar { width: 144rpx; height: 144rpx; flex-shrink: 0; border-radius: 72rpx; background: #E9EAED; }
	.profile-avatar-fallback { display: flex; align-items: center; justify-content: center; color: #398FEA; background: #DDEBFA; font-size: 48rpx; font-weight: 800; }
	.profile-main { min-width: 0; margin-left: 26rpx; }
	.profile-name { color: #22232A; font-size: 38rpx; line-height: 52rpx; font-weight: 800; }
	.tag-row { display: flex; margin-top: 16rpx; }
	.tag { margin-right: 10rpx; padding: 6rpx 14rpx; border-radius: 8rpx; font-size: 21rpx; line-height: 28rpx; }
	.tag-gray { color: #777984; background: #F0F1F4; }
	.tag-blue { color: #2C8FEA; background: #E7F3FF; }
	.coach-no { margin-top: 15rpx; color: #A0A1A9; font-size: 22rpx; }
	.info-card { padding: 0 26rpx; }
	.info-row { display: flex; min-height: 88rpx; padding: 20rpx 0; align-items: center; border-bottom: 1rpx solid #F0F0F2; box-sizing: border-box; }
	.info-row:last-child { border-bottom: 0; }
	.info-label { width: 150rpx; flex-shrink: 0; color: #8F919B; font-size: 25rpx; }
	.info-value { flex: 1; color: #303139; font-size: 26rpx; text-align: right; }
	.info-value-multi { line-height: 38rpx; }
	.section-card { padding: 28rpx 26rpx; }
	.section-title { color: #22232A; font-size: 29rpx; line-height: 42rpx; font-weight: 800; }
	.paragraph { margin-top: 18rpx; color: #666872; font-size: 26rpx; line-height: 42rpx; white-space: pre-wrap; }
	.certificate-grid { display: flex; flex-wrap: wrap; margin-top: 20rpx; }
	.certificate { width: 205rpx; height: 205rpx; margin: 0 16rpx 16rpx 0; border-radius: 12rpx; background: #F0F0F2; }
	.booking-disabled { padding: 16rpx 0 6rpx; color: #B0B1B8; text-align: center; font-size: 23rpx; }
	.loading-state, .empty-state { display: flex; min-height: 600rpx; align-items: center; justify-content: center; color: #A0A1A9; font-size: 26rpx; }
	.empty-state { color: #FF541A; }
</style>
