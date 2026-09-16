<template>
	<view class="members-page">
		<view class="search-box">
			<input v-model.trim="keyword" placeholder="搜索会员称呼、姓名、手机号或会员ID" confirm-type="search" @confirm="search" />
			<view class="search-button" @click="search">搜索</view>
		</view>

		<view class="member-tabs">
			<view class="member-tab" :class="{ active: memberStatus === 'active' }" @click="changeStatus('active')">在籍会员</view>
			<view class="member-tab" :class="{ active: memberStatus === 'expired' }" @click="changeStatus('expired')">过期会员</view>
		</view>

		<view class="summary" v-if="loaded">
			<text>{{ memberStatus === 'active' ? '在籍会员' : '过期会员' }}</text>
			<text>{{ total }} 人</text>
		</view>

		<view class="member-card" v-for="item in members" :key="item.memberId" @click="goMemberCourses(item)">
			<view class="member-head">
				<image :src="item.headImgUrl || '/static/image/my_img.png'" mode="aspectFill" />
				<view class="member-main">
					<view class="name-line">
						<text class="member-name">{{ item.memberOriginalName || '未命名会员' }}</text>
						<text class="active-tag" :class="{ expired: memberStatus === 'expired' }">
							{{ memberStatus === 'active' ? '服务中' : '已过期' }}
						</text>
					</view>
					<view class="member-meta">ID {{ item.memberId }}<text v-if="item.memberMobile"> · {{ item.memberMobile }}</text></view>
				</view>
				<view class="member-alias" @click.stop="editAlias(item)">
					<view class="alias-heading">
						<text class="alias-label">备注名</text>
						<text class="edit-alias">编辑</text>
					</view>
					<text class="alias-value">{{ item.memberAlias || '未设置' }}</text>
				</view>
			</view>

			<view class="benefit-summary">
				<view>
					<text class="value">{{ Number(item.benefitCount || 0) }}</text>
					<text class="label">全部课程</text>
				</view>
				<view>
					<text class="value">{{ Number(item.activeBenefitCount || 0) }}</text>
					<text class="label">有效权益</text>
				</view>
				<view>
					<text class="value orange">{{ Number(item.activeUnlimitedBenefitCount) > 0 ? '含不限次' : Number(item.remainingLessons || 0) }}</text>
					<text class="label">剩余课时</text>
				</view>
				<view>
					<text class="value">{{ Number(item.frozenLessons || 0) }}</text>
					<text class="label">已约课时</text>
				</view>
			</view>

			<view class="member-foot">
				<text class="course-names">{{ item.activeProductNames || (memberStatus === 'active' ? '查看会员课程' : '查看历史课程') }}</text>
				<text class="view-course">查看课程 ›</text>
			</view>
		</view>

		<view class="empty" v-if="loaded && !members.length">
			<view class="empty-title">{{ memberStatus === 'active' ? '暂无在籍会员' : '暂无过期会员' }}</view>
			<view class="empty-tip">{{ memberStatus === 'active' ? '有生效中或请假中权益的会员会显示在这里' : '没有有效权益的历史服务会员会显示在这里' }}</view>
		</view>
		<view class="loading-tip" v-if="loading && members.length">加载中...</view>
		<view class="loading-tip" v-else-if="loaded && members.length && !hasMore">没有更多会员了</view>

		<coach-tabbar active="members" :coach-type="1" />
	</view>
</template>

<script>
	import CoachTabbar from '@/components/coach-tabbar/coach-tabbar.vue'
	import { getPrivateCoachMembers, updatePrivateCoachMemberAlias } from '@/api/private-training.js'

	export default {
		components: { CoachTabbar },
		data() {
			return {
				keyword: '',
				memberStatus: 'active',
				members: [],
				total: 0,
				page: 1,
				limit: 15,
				hasMore: true,
				loading: false,
				loaded: false,
				requestSeq: 0,
				aliasSavingId: null
			}
		},
		onShow() {
			this.loadMembers(true);
		},
		onPullDownRefresh() {
			this.loadMembers(true, () => uni.stopPullDownRefresh());
		},
		onReachBottom() {
			if (this.hasMore) this.loadMembers(false);
		},
		methods: {
			changeStatus(status) {
				if (this.memberStatus === status) return;
				this.memberStatus = status;
				this.loadMembers(true);
			},
			search() {
				this.loadMembers(true);
			},
			loadMembers(reset, done) {
				if (this.loading && !reset) {
					done && done();
					return;
				}
				if (reset) {
					this.page = 1;
					this.hasMore = true;
				}
				const requestSeq = ++this.requestSeq;
				this.loading = true;
				getPrivateCoachMembers({
					page: this.page,
					limit: this.limit,
					keyword: this.keyword,
					status: this.memberStatus
				}).then(res => {
					if (requestSeq !== this.requestSeq) {
						done && done();
						return;
					}
					const data = res.data || {};
					const list = data.list || [];
					this.members = reset ? list : this.members.concat(list);
					this.total = Number(data.total || 0);
					this.hasMore = !!data.hasMore;
					if (this.hasMore) this.page += 1;
				}).catch(e => {
					if (requestSeq !== this.requestSeq) {
						done && done();
						return;
					}
					if (reset) {
						this.members = [];
						this.total = 0;
					}
					this.config.Toast((e && e.message) || '会员列表加载失败');
				}).then(() => {
					if (requestSeq === this.requestSeq) {
						this.loaded = true;
						this.loading = false;
					}
					done && done();
				});
			},
			goMemberCourses(item) {
				if (!item || !item.memberId) return;
				uni.navigateTo({
					url: '/pagesA/private_coach_member_courses/private_coach_member_courses?memberId=' + item.memberId
				});
			},
			editAlias(item) {
				if (!item || !item.memberId || this.aliasSavingId) return;
				uni.showModal({
					title: '设置备注名',
					editable: true,
					content: item.memberAlias || '',
					placeholderText: '留空可清除备注名',
					confirmText: '保存',
					cancelText: '取消',
					success: (res) => {
						if (!res.confirm) return;
						const aliasName = String(res.content || '').trim();
						this.aliasSavingId = item.memberId;
						updatePrivateCoachMemberAlias({ memberId: item.memberId, aliasName }).then(() => {
							this.$set(item, 'memberAlias', aliasName);
							this.$set(item, 'memberName', aliasName || item.memberOriginalName || '未命名会员');
							uni.showToast({ title: aliasName ? '备注名已保存' : '已清除备注名', icon: 'none' });
						}).catch(e => {
							this.config.Toast((e && e.message) || '备注名保存失败');
						}).then(() => { this.aliasSavingId = null; });
					}
				});
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F4F4F6; }
	.members-page { min-height: 100vh; padding: 24rpx 24rpx calc(130rpx + env(safe-area-inset-bottom)); background: #F4F4F6; box-sizing: border-box; }
	.search-box { display: flex; align-items: center; padding: 18rpx 20rpx; background: #FFF; border-radius: 20rpx; }
	.search-box input { height: 66rpx; padding: 0 20rpx; flex: 1; background: #F5F5F7; border-radius: 33rpx; font-size: 23rpx; }
	.search-button { display: flex; height: 66rpx; margin-left: 14rpx; padding: 0 27rpx; align-items: center; color: #FFF; background: #FF5617; border-radius: 33rpx; font-size: 23rpx; font-weight: 800; }
	.member-tabs { display: flex; margin-top: 20rpx; padding: 8rpx; background: #FFF; border-radius: 18rpx; }
	.member-tab { display: flex; height: 66rpx; flex: 1; align-items: center; justify-content: center; color: #8F9097; border-radius: 14rpx; font-size: 25rpx; font-weight: 800; }
	.member-tab.active { color: #FFF; background: #FF5617; box-shadow: 0 8rpx 18rpx rgba(255, 86, 23, .18); }
	.summary { display: flex; justify-content: space-between; padding: 28rpx 6rpx 18rpx; color: #24252A; font-size: 27rpx; font-weight: 900; }
	.summary text:last-child { color: #FF5617; font-size: 23rpx; }
	.member-card { margin-bottom: 20rpx; padding: 26rpx; background: #FFF; border-radius: 22rpx; box-shadow: 0 8rpx 24rpx rgba(28, 30, 36, .04); }
	.member-head { display: flex; align-items: center; }
	.member-head image { width: 86rpx; height: 86rpx; flex: 0 0 auto; border-radius: 50%; }
	.member-main { min-width: 0; margin-left: 20rpx; flex: 1; }
	.name-line { display: flex; align-items: center; min-width: 0; }
	.member-name { overflow: hidden; max-width: 270rpx; color: #222328; font-size: 29rpx; font-weight: 900; text-overflow: ellipsis; white-space: nowrap; }
	.member-alias { flex: 0 0 174rpx; min-width: 0; margin-left: 20rpx; padding: 14rpx 16rpx; box-sizing: border-box; background: #FFF6F0; border: 1rpx solid #FFE8D9; border-radius: 16rpx; }
	.alias-heading { display: flex; align-items: center; justify-content: space-between; gap: 10rpx; }
	.alias-label { color: #AD8A76; font-size: 18rpx; }
	.alias-value { display: block; margin-top: 8rpx; color: #583E30; font-size: 27rpx; font-weight: 700; line-height: 1.4; word-break: break-all; }
	.edit-alias { color: #F36A2C; font-size: 18rpx; white-space: nowrap; }
	.active-tag { margin-left: 14rpx; padding: 5rpx 11rpx; color: #168F56; background: #E8F7EF; border-radius: 15rpx; font-size: 18rpx; }
	.active-tag.expired { color: #909199; background: #F0F1F3; }
	.member-meta { overflow-wrap: anywhere; margin-top: 9rpx; color: #92939A; font-size: 21rpx; }
	.benefit-summary { display: flex; margin-top: 24rpx; padding: 20rpx 0; background: #F8F8F9; border-radius: 16rpx; }
	.benefit-summary view { display: flex; min-width: 0; flex: 1; flex-direction: column; align-items: center; }
	.value { color: #26272C; font-size: 30rpx; font-weight: 900; }
	.value.orange { color: #FF5617; }
	.label { margin-top: 6rpx; color: #9A9BA3; font-size: 19rpx; }
	.member-foot { display: flex; margin-top: 20rpx; padding-top: 18rpx; align-items: center; border-top: 1rpx solid #EFF0F2; }
	.course-names { overflow: hidden; min-width: 0; flex: 1; color: #85868D; font-size: 21rpx; text-overflow: ellipsis; white-space: nowrap; }
	.view-course { margin-left: 18rpx; color: #FF5617; font-size: 21rpx; font-weight: 800; }
	.empty { margin-top: 120rpx; color: #999; text-align: center; }
	.empty-title { color: #777980; font-size: 28rpx; font-weight: 800; }
	.empty-tip { margin-top: 14rpx; font-size: 21rpx; line-height: 34rpx; }
	.loading-tip { padding: 25rpx 0; color: #A2A3AA; text-align: center; font-size: 21rpx; }
</style>
