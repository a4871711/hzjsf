<template>
	<view class="course-page">
		<view class="store-row" @click="selectStore">
			<u-icon name="map-fill" color="#FF541A" size="19"></u-icon>
			<text class="store-name">{{ currentStore.storeName || '选择门店' }}</text>
			<u-icon name="arrow-down" color="#9B9CA5" size="14"></u-icon>
		</view>

		<view class="section-tabs">
			<view class="section-tab" :class="{ active: activeTab === 'coach' }" @click="switchSection('coach')">教练</view>
			<view class="section-tab" :class="{ active: activeTab === 'course' }" @click="switchSection('course')">课程</view>
		</view>

		<view v-if="activeTab === 'coach'">
			<view class="coach-list" v-if="coachList.length">
				<view class="coach-row" v-for="item in coachList" :key="item.id" @click="openCoachDetail(item)">
					<image v-if="item.avatarUrl" class="coach-avatar" :src="item.avatarUrl" mode="aspectFill"></image>
					<view v-else class="coach-avatar coach-avatar-fallback">{{ coachInitial(item.coachName) }}</view>
					<view class="coach-main">
						<view class="coach-title-row">
							<text class="coach-name">{{ item.coachName || '教练' }}</text>
							<text class="coach-type-tag">{{ coachTypeText(item.coachType) }}</text>
							<text class="coach-level-tag" v-if="item.coachLevel">{{ item.coachLevel }}</text>
						</view>
						<text class="coach-mobile">手机号：{{ item.mobile || '暂无手机号' }}</text>
					</view>
					<view class="coach-rating"><text>{{ coachScoreText(item.comprehensiveScore) }}</text><text>综合评分</text></view>
					<u-icon name="arrow-right" color="#B4B6BF" size="17"></u-icon>
				</view>
			</view>
			<view class="empty" v-else-if="!coachLoading">
				<u-icon name="account" color="#C5C6CC" size="48"></u-icon>
				<text>{{ coachError || (currentStore.storeAddrId ? '当前门店暂无教练' : '请先选择门店') }}</text>
			</view>
			<view class="loading-text" v-if="coachLoading">教练加载中...</view>
			<view class="loading-text retry-text" v-else-if="coachError" @click="loadCoaches(false)">加载失败，点击重试</view>
			<view class="loading-text" v-else-if="coachList.length" @click="loadCoaches(false)">{{ coachNoMore ? '已经到底了' : '点击或上拉加载更多' }}</view>
		</view>

		<view v-show="activeTab === 'course'">
		<view class="search-box">
			<u-icon name="search" color="#A8A9B2" size="21"></u-icon>
			<input v-model="keyword" confirm-type="search" placeholder="搜索课程" placeholder-class="search-placeholder"
				@confirm="applySearch" />
			<view class="clear-search" v-if="keyword" @click="clearSearch">清除</view>
		</view>

        <view class="category-row">
            <view v-for="item in courseCategories" :key="item.value"
                class="category-pill" :class="{ selected: courseKind === item.value }"
                @click="selectCategory(item.value)">{{ item.label }}</view>
        </view>
		<view class="filter-row">
			<picker class="filter-picker" :range="serviceOptions" range-key="label" :value="serviceIndex"
				@change="onServiceChange">
				<view class="filter-pill">
					<text class="filter-label">{{ serviceOptions[serviceIndex].label }}</text>
					<u-icon class="filter-arrow" name="arrow-down" color="#A2A3AB" size="12"></u-icon>
				</view>
			</picker>
			<picker class="filter-picker" :range="sortOptions" range-key="label" :value="sortIndex"
				@change="onSortChange">
				<view class="filter-pill">
					<text class="filter-label">{{ sortOptions[sortIndex].label }}</text>
					<u-icon class="filter-arrow" name="arrow-down" color="#A2A3AB" size="12"></u-icon>
				</view>
			</picker>
		</view>

		<view class="course-list" v-if="list.length">
			<private-course-card v-for="item in list" :key="item.id" :item="item" @select="openDetail" />
		</view>

		<view class="empty" v-else-if="loaded">
			<u-icon name="file-text" color="#C5C6CC" size="48"></u-icon>
			<text>{{ emptyText }}</text>
			<view class="reset-btn" v-if="hasFilter" @click="resetFilters">清空筛选</view>
		</view>

		<view class="loading-text" v-if="loading">课程加载中...</view>
		<view class="loading-text" v-else-if="list.length">{{ noMore ? '已经到底了' : '上拉加载更多' }}</view>
		</view>
	</view>
</template>

<script>
	import { getPrivateProductList, getStorePrivateCoaches } from '@/api/private-training.js'
	import { getMyStore } from '@/api/index.js'
	import PrivateCourseCard from '@/components/private-course-card.vue'

	export default {
		components: { PrivateCourseCard },
		data() {
			return {
				activeTab: 'course',
				coachList: [],
				coachPage: 1,
				coachLoading: false,
				coachLoaded: false,
				coachNoMore: false,
				coachError: '',
				coachRequestSequence: 0,
				storeRequestSequence: 0,
				keyword: '',
				courseKind: '',
                courseCategories: [
                    { label: '全部', value: '' },
                    { label: '体验课', value: 'experience' },
                    { label: '伴练', value: 'companion' },
                    { label: '小班课', value: 'group' },
                    { label: '私教', value: 'private' }
                ],
				serviceOptions: [
					{ label: '服务类型', value: '' },
					{ label: '一对一', value: 1 },
					{ label: '一对多', value: 2 }
				],
				serviceIndex: 0,
				sortOptions: [
					{ label: '默认排序', value: '' },
					{ label: '价格升序', value: 'priceAsc' },
					{ label: '价格降序', value: 'priceDesc' },
					{ label: '最新上架', value: 'newest' }
				],
				sortIndex: 0,
				currentStore: {},
				list: [],
				page: 1,
				limit: 10,
				total: 0,
				loading: false,
				loaded: false,
				noMore: false,
				initialized: false,
				requestSequence: 0
			}
		},
		computed: {
			emptyText() {
				return this.hasFilter ? '当前筛选下暂无课程' : '当前门店暂无可购买课程';
			},
			hasFilter() {
				return !!(this.keyword || this.courseKind || this.serviceIndex || this.sortIndex);
			}
		},
		onShow() {
			// tabBar 页面会被缓存，每次切回时都重新拉取，避免首次请求失败后一直保留空列表。
			this.loadCurrentStore(true);
		},
		onPullDownRefresh() {
			this.loadCurrentStore(true, () => uni.stopPullDownRefresh());
		},
		onReachBottom() {
			if (this.activeTab === 'coach') this.loadCoaches(false);
			else if (!this.noMore) this.loadList(false);
		},
		onUnload() {
			// 页面销毁后让未完成请求失效，避免异步回调继续更新页面。
			this.requestSequence += 1;
			this.coachRequestSequence += 1;
			this.storeRequestSequence += 1;
		},
		methods: {
			coachTypeText(type) {
				return Number(type) === 2 ? '自由教练' : Number(type) === 3 ? '伴练' : '私教';
			},
			switchSection(tab) {
				if (this.activeTab === tab) return;
				this.activeTab = tab;
				if (tab === 'coach' && !this.coachLoaded) this.loadCoaches(false);
				if (tab === 'course' && !this.loaded) this.loadList(true);
			},
			resetCoaches() {
				this.coachRequestSequence += 1;
				this.coachList = [];
				this.coachPage = 1;
				this.coachLoading = false;
				this.coachLoaded = false;
				this.coachNoMore = false;
				this.coachError = '';
			},
			loadCoaches(reset, done) {
				if (reset) this.resetCoaches();
				if (!this.currentStore.storeAddrId || this.coachLoading || this.coachNoMore) {
					done && done();
					return;
				}
				const sequence = ++this.coachRequestSequence;
				this.coachLoading = true;
				this.coachError = '';
				// 私教与课程统一使用门店地址ID，不能再传旧教练接口的主门店ID。
				getStorePrivateCoaches({ storeId: this.currentStore.storeAddrId, page: this.coachPage, limit: this.limit }).then((res) => {
					if (sequence !== this.coachRequestSequence) return;
					const data = res.data || {};
					const rows = data.list || [];
					this.coachList = this.coachList.concat(rows);
					this.coachNoMore = data.totalCount != null
						? this.coachList.length >= Number(data.totalCount) : rows.length < this.limit;
					this.coachPage += 1;
					this.coachLoaded = true;
				}).catch((e) => {
					if (sequence !== this.coachRequestSequence) return;
					this.coachError = (e && e.message) || '教练加载失败';
				}).finally(() => {
					if (sequence === this.coachRequestSequence) this.coachLoading = false;
					done && done();
				});
			},
			openCoachDetail(item) {
				if (!item || !item.id || !this.currentStore.storeAddrId) return;
				const url = '/pagesA/private_coach_detail/private_coach_detail?coachId=' +
					encodeURIComponent(item.id) + '&storeId=' + encodeURIComponent(this.currentStore.storeAddrId);
				uni.navigateTo({ url });
			},
			coachScoreText(value) {
				const score = Number(value);
				return value == null || String(value).trim() === '' || !isFinite(score) ? '--' : score.toFixed(1);
			},
			coachInitial(name) {
				return String(name || '教').slice(0, 1);
			},
			refreshSection(done) {
				// 两个标签共用门店，刷新时同时失效旧列表，按当前标签加载。
				this.resetCoaches();
				this.requestSequence += 1;
				this.list = [];
				this.loaded = false;
				this.loading = false;
				if (this.activeTab === 'coach') this.loadCoaches(false, done);
				else this.loadList(true, done);
			},
			loadCurrentStore(force, done) {
				const sequence = ++this.storeRequestSequence;
				const location = this.$store.state.latilongi || {};
				getMyStore({
					offset: 0,
					limit: 1,
					userLng: location.longitude,
					userLat: location.latitude
				}).then((res) => {
					if (sequence !== this.storeRequestSequence) { done && done(); return; }
					const store = ((res.data || [])[0]) || {};
					const changed = String(store.storeAddrId || '') !== String(this.currentStore.storeAddrId || '');
					this.currentStore = store;
					if (!this.initialized || changed || force) {
						this.initialized = true;
						this.refreshSection(done);
					} else {
						done && done();
					}
				}).catch(() => {
					if (sequence !== this.storeRequestSequence) { done && done(); return; }
					if (!this.initialized || force) {
						this.initialized = true;
						this.currentStore = {};
						this.refreshSection(done);
					} else {
						done && done();
					}
				});
			},
			buildParams() {
				const service = this.serviceOptions[this.serviceIndex];
				const sort = this.sortOptions[this.sortIndex];
				const params = { page: this.page, limit: this.limit };
				if (this.currentStore.storeAddrId) params.storeId = this.currentStore.storeAddrId;
				if (this.keyword.trim()) params.keyword = this.keyword.trim();
				if (this.courseKind) params.courseKind = this.courseKind;
				if (service && service.value) params.serviceType = service.value;
				if (sort && sort.value) params.sort = sort.value;
				return params;
			},
			loadList(reset, done) {
				if (!reset && this.loading) {
					done && done();
					return;
				}
				if (reset) {
					this.page = 1;
                    this.list = [];
                    this.loaded = false;
					this.noMore = false;
				}
				const sequence = ++this.requestSequence;
				this.loading = true;
				getPrivateProductList(this.buildParams()).then((res) => {
					if (sequence !== this.requestSequence) return;
					const data = res.data || {};
					const rows = data.list || [];
					this.total = Number(data.totalCount || 0);
					this.list = reset ? rows : this.list.concat(rows);
					this.noMore = this.list.length >= this.total;
					if (!this.noMore) this.page += 1;
					this.loaded = true;
					this.loading = false;
					done && done();
				}).catch((e) => {
					if (sequence !== this.requestSequence) return;
					this.loading = false;
					this.loaded = true;
					this.config.Toast((e && e.message) || '课程加载失败');
					done && done();
				});
			},
			selectStore() {
				uni.navigateTo({ url: '/pagesA/select_store/select_store?type=1' });
			},
			applySearch() {
				this.loadList(true);
			},
			clearSearch() {
				this.keyword = '';
				this.loadList(true);
			},
			selectCategory(value) {
                if (this.courseKind === value) return;
                this.courseKind = value;
				this.loadList(true);
			},
			onServiceChange(e) {
				this.serviceIndex = Number(e.detail.value || 0);
				this.loadList(true);
			},
			onSortChange(e) {
				this.sortIndex = Number(e.detail.value || 0);
				this.loadList(true);
			},
			resetFilters() {
				this.keyword = '';
				this.courseKind = '';
				this.serviceIndex = 0;
				this.sortIndex = 0;
				this.loadList(true);
			},
			openDetail(item) {
				let url = '/pagesA/private_course_detail/private_course_detail?id=' + item.id;
				if (this.currentStore.storeAddrId) url += '&storeId=' + this.currentStore.storeAddrId;
				uni.navigateTo({ url });
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F5F5F7; }
	.course-page { min-height: 100vh; padding-bottom: 32rpx; background: #F5F5F7; box-sizing: border-box; }
	.section-tabs { display: flex; padding: 12rpx 30rpx 24rpx; background: #FFF; }
	.section-tab { flex: 1; padding: 18rpx 0; text-align: center; color: #777984; font-size: 30rpx; border-bottom: 4rpx solid transparent; }
	.section-tab.active { color: #FF541A; border-bottom-color: #FF541A; font-weight: 700; }
	.coach-list { padding: 0 22rpx; background: #F5F5F7; }
	.coach-row { display: flex; min-height: 138rpx; padding: 24rpx 16rpx; align-items: center; border-bottom: 1rpx solid #ECECF0; background: #FFF; box-sizing: border-box; }
	.coach-row:first-child { border-radius: 20rpx 20rpx 0 0; }
	.coach-row:last-child { border-bottom: 0; border-radius: 0 0 20rpx 20rpx; }
	.coach-avatar { display: block; width: 112rpx; height: 112rpx; flex-shrink: 0; border-radius: 56rpx; background: #E9EAED; }
	.coach-avatar-fallback { display: flex; align-items: center; justify-content: center; color: #398FEA; background: #DDEBFA; font-size: 38rpx; font-weight: 700; }
	.coach-main { flex: 1; min-width: 0; margin-left: 24rpx; }
	.coach-title-row { display: flex; min-width: 0; align-items: center; overflow: hidden; }
	.coach-name { max-width: 230rpx; overflow: hidden; color: #22232A; font-size: 30rpx; line-height: 42rpx; font-weight: 800; text-overflow: ellipsis; white-space: nowrap; }
	.coach-type-tag, .coach-level-tag { flex-shrink: 0; margin-left: 12rpx; padding: 5rpx 12rpx; border-radius: 8rpx; font-size: 20rpx; line-height: 26rpx; }
	.coach-type-tag { color: #777984; background: #F0F1F4; }
	.coach-level-tag { color: #2C8FEA; background: #E7F3FF; }
	.coach-rating { flex-shrink: 0; margin: 0 16rpx; text-align: center; }
	.coach-rating text { display: block; color: #FF541A; font-size: 32rpx; font-weight: 800; }
	.coach-rating text + text { margin-top: 6rpx; color: #999; font-size: 20rpx; font-weight: 400; }
	.coach-mobile { display: block; margin-top: 18rpx; overflow: hidden; color: #8F919B; font-size: 24rpx; line-height: 34rpx; text-overflow: ellipsis; white-space: nowrap; }
	.retry-text { color: #FF541A; }
	.store-row { display: flex; height: 86rpx; padding: 0 30rpx; align-items: center; background: #FFF; }
	.store-name { max-width: 520rpx; margin: 0 12rpx; color: #22232A; font-size: 29rpx; font-weight: 700; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.search-box { display: flex; height: 78rpx; margin: 24rpx 30rpx; padding: 0 26rpx; align-items: center; border-radius: 39rpx; background: #F1F1F3; box-sizing: border-box; }
	.search-box input { flex: 1; height: 78rpx; margin-left: 18rpx; color: #33343A; font-size: 27rpx; }
	.search-placeholder { color: #A8A9B2; }
	.clear-search { padding-left: 18rpx; color: #FF541A; font-size: 23rpx; }
	.filter-row { display: flex; width: 100%; padding: 0 24rpx 4rpx; box-sizing: border-box; }
	.filter-picker { width: 0; min-width: 0; flex: 1; margin-right: 12rpx; overflow: hidden; }
	.filter-picker:last-child { margin-right: 0; }
	.filter-pill { position: relative; display: flex; width: 100%; height: 62rpx; padding: 0 32rpx; align-items: center; justify-content: center; border-radius: 31rpx; background: #FFF; color: #777984; font-size: 23rpx; white-space: nowrap; box-sizing: border-box; overflow: hidden; }
	.filter-label { display: block; width: 100%; min-width: 0; overflow: hidden; text-align: center; text-overflow: ellipsis; white-space: nowrap; }
	.filter-arrow { position: absolute; top: 50%; right: 15rpx; transform: translateY(-50%); }
	.course-list { padding: 22rpx 22rpx 0; }
    .category-row { display: flex; gap: 10rpx; padding: 4rpx 24rpx 24rpx; }
    .category-pill { flex: 1; min-width: 0; padding: 16rpx 0; text-align: center; border-radius: 40rpx; background: #ECEEF2; color: #656975; font-size: 25rpx; white-space: nowrap; }
    .category-pill.selected { color: #FFF; background: #FF541A; font-weight: 700; }
	.empty { display: flex; min-height: 560rpx; flex-direction: column; align-items: center; justify-content: center; color: #999AA2; font-size: 26rpx; }
	.empty > text { margin-top: 24rpx; }
	.reset-btn { margin-top: 28rpx; padding: 14rpx 34rpx; border: 1rpx solid #FF541A; border-radius: 32rpx; color: #FF541A; }
	.loading-text { padding: 18rpx 0 34rpx; color: #A5A6AD; text-align: center; font-size: 22rpx; }
</style>
