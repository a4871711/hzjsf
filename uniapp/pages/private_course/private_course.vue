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
							<text class="coach-type-tag">私教</text>
							<text class="coach-level-tag" v-if="item.coachLevel">{{ item.coachLevel }}</text>
						</view>
						<text class="coach-mobile">手机号：{{ item.mobile || '暂无手机号' }}</text>
					</view>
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

		<view class="filter-row">
			<picker class="filter-picker" :range="productTypeOptions" range-key="label" :value="productTypeIndex"
				@change="onProductTypeChange">
				<view class="filter-pill">
					<text class="filter-label">{{ productTypeOptions[productTypeIndex].label }}</text>
					<u-icon class="filter-arrow" name="arrow-down" color="#A2A3AB" size="12"></u-icon>
				</view>
			</picker>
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
			<view class="course-card" v-for="item in list" :key="item.id" @click="openDetail(item)">
				<image class="course-cover" :src="item.coverUrl || fallbackCover" mode="aspectFill"></image>
				<view class="benefit-price-box" v-if="hasBenefitPrice(item)">
					<text class="benefit-price-label">权益价</text>
					<text class="benefit-price-currency">¥</text>
					<text class="benefit-price-value">{{ priceText(item.benefitPrice) }}</text>
				</view>
				<view class="course-content">
					<view class="course-name ellipsis">{{ item.productName }}</view>
					<view class="tag-row">
						<text class="tag primary">{{ courseKindText(item) }}</text>
						<text class="tag">{{ serviceTypeText(item.serviceType) }}</text>
						<text class="tag" v-if="item.categoryName">{{ item.categoryName }}</text>
					</view>
					<view class="course-meta">
						<text v-if="Number(item.lessonCountVisible) !== 0">{{ item.lessonCount || 0 }} 课时 · </text>单次 {{ item.durationMinutes || 0 }} 分钟 · {{ validityText(item.validityDays) }}
					</view>
					<view class="store-text ellipsis">适用门店：{{ item.storeNames || '进入详情查看' }}</view>
					<view class="price-row">
						<text class="price-label">课程价</text>
						<text class="currency">¥</text>
						<text class="price">{{ priceText(item.salePrice) }}</text>
						<text class="origin-price" v-if="showOrigin(item)">¥{{ priceText(item.originalPrice) }}</text>
						<view class="buy-btn" :class="{ disabled: !canBuy(item) }" @click.stop="buyOrView(item)">
							{{ buyButtonText(item) }}
						</view>
					</view>
				</view>
			</view>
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
	import { getPrivateProductList, getPrivateProductTypes, getStorePrivateCoaches } from '@/api/private-training.js'
	import { getMyStore } from '@/api/index.js'

	export default {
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
				productTypeOptions: [{ label: '商品类型', value: '' }],
				productTypeIndex: 0,
				serviceOptions: [
					{ label: '服务类型', value: '' },
					{ label: '一对一', value: 1 },
					{ label: '一对多', value: 2 }
				],
				serviceIndex: 0,
				sortOptions: [
					{ label: '排序', value: '' },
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
				requestSequence: 0,
				fallbackCover: '/static/image/card_bg.png'
			}
		},
		computed: {
			emptyText() {
				return '当前门店暂无可购买课程';
			},
			hasFilter() {
				return !!(this.keyword || this.productTypeIndex || this.serviceIndex || this.sortIndex);
			}
		},
		onLoad() {
			this.loadProductTypes();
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
			loadProductTypes() {
				getPrivateProductTypes().then((res) => {
					const rows = res.data || [];
					this.productTypeOptions = [{ label: '商品类型', value: '' }].concat(rows.map((item) => ({
						label: item.typeName,
						value: item.id
					})));
				}).catch(() => {
					this.productTypeOptions = [{ label: '商品类型', value: '' }];
					this.productTypeIndex = 0;
				});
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
				const productType = this.productTypeOptions[this.productTypeIndex] || this.productTypeOptions[0];
				const service = this.serviceOptions[this.serviceIndex];
				const sort = this.sortOptions[this.sortIndex];
				const params = { page: this.page, limit: this.limit };
				if (this.currentStore.storeAddrId) params.storeId = this.currentStore.storeAddrId;
				if (this.keyword.trim()) params.keyword = this.keyword.trim();
				if (productType && productType.value) params.productTypeId = productType.value;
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
			onProductTypeChange(e) {
				this.productTypeIndex = Number(e.detail.value || 0);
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
				this.productTypeIndex = 0;
				this.serviceIndex = 0;
				this.sortIndex = 0;
				this.loadList(true);
			},
			openDetail(item) {
				let url = '/pagesA/private_course_detail/private_course_detail?id=' + item.id;
				if (this.currentStore.storeAddrId) url += '&storeId=' + this.currentStore.storeAddrId;
				uni.navigateTo({ url });
			},
			buyOrView(item) {
				if (this.isUpcoming(item)) {
					this.config.Toast('课程尚未开售');
					return;
				}
				if (this.isSoldOut(item)) {
					this.config.Toast('当前课程已售罄');
					return;
				}
				this.openDetail(item);
			},
			courseKindText(item) {
				if (item.typeName === '团课' || item.typeName === '小班课') return '小班课';
				if (item.typeName === '体验服务') return '体验课';
				return '私教课程';
			},
			serviceTypeText(value) {
				return Number(value) === 2 ? '一对多' : '一对一';
			},
			validityText(value) {
				return Number(value) === -1 ? '长期有效' : '有效期 ' + Number(value || 0) + ' 天';
			},
			priceText(value) {
				const n = Number(value);
				return isNaN(n) ? '0' : (Number.isInteger(n) ? String(n) : n.toFixed(2));
			},
			hasBenefitPrice(item) {
				const value = item && item.benefitPrice;
				return value !== null && value !== undefined && String(value).trim() !== '' && !isNaN(Number(value));
			},
			showOrigin(item) {
				return Number(item.originalPrice) > Number(item.salePrice);
			},
			isSoldOut(item) {
				const stock = item.saleStock;
				// 后端 sale_stock 为 NULL 时表示不限量，响应序列化后可能是空字符串。
				if (stock === null || stock === undefined || String(stock).trim() === '') return false;
				return Number(item.soldCount || 0) >= Number(stock);
			},
			isUpcoming(item) {
				if (!item.listingAt) return false;
				const value = typeof item.listingAt === 'string' ? item.listingAt.replace(/-/g, '/') : item.listingAt;
				const time = new Date(value).getTime();
				return !isNaN(time) && time > Date.now();
			},
			canBuy(item) {
				return !this.isSoldOut(item) && !this.isUpcoming(item);
			},
			buyButtonText(item) {
				if (this.isSoldOut(item)) return '已售罄';
				if (this.isUpcoming(item)) return '待开售';
				return '去购买';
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
	.coach-mobile { display: block; margin-top: 18rpx; overflow: hidden; color: #8F919B; font-size: 24rpx; line-height: 34rpx; text-overflow: ellipsis; white-space: nowrap; }
	.retry-text { color: #FF541A; }
	.store-row { display: flex; height: 86rpx; padding: 0 30rpx; align-items: center; background: #FFF; }
	.store-name { max-width: 520rpx; margin: 0 12rpx; color: #22232A; font-size: 29rpx; font-weight: 700; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.search-box { display: flex; height: 78rpx; margin: 4rpx 30rpx 20rpx; padding: 0 26rpx; align-items: center; border-radius: 39rpx; background: #F1F1F3; box-sizing: border-box; }
	.search-box input { flex: 1; height: 78rpx; margin-left: 18rpx; color: #33343A; font-size: 27rpx; }
	.search-placeholder { color: #A8A9B2; }
	.clear-search { padding-left: 18rpx; color: #FF541A; font-size: 23rpx; }
	.filter-row { display: flex; width: 100%; padding: 20rpx 24rpx; background: #FFF; border-bottom: 1rpx solid #E9E9EC; box-sizing: border-box; }
	.filter-picker { width: 0; min-width: 0; flex: 1; margin-right: 12rpx; overflow: hidden; }
	.filter-picker:last-child { margin-right: 0; }
	.filter-pill { position: relative; display: flex; width: 100%; height: 62rpx; padding: 0 32rpx; align-items: center; justify-content: center; border-radius: 31rpx; background: #F2F2F4; color: #777984; font-size: 23rpx; white-space: nowrap; box-sizing: border-box; overflow: hidden; }
	.filter-label { display: block; width: 100%; min-width: 0; overflow: hidden; text-align: center; text-overflow: ellipsis; white-space: nowrap; }
	.filter-arrow { position: absolute; top: 50%; right: 15rpx; transform: translateY(-50%); }
	.course-list { padding: 22rpx 22rpx 0; }
	.course-card { position: relative; display: flex; min-height: 250rpx; margin-bottom: 20rpx; padding: 22rpx; border-radius: 24rpx; background: #FFF; box-shadow: 0 8rpx 28rpx rgba(35, 36, 42, .05); box-sizing: border-box; }
	.course-cover { width: 210rpx; height: 210rpx; flex-shrink: 0; border-radius: 20rpx; background: #F0F0F0; }
	.course-content { flex: 1; min-width: 0; margin-left: 22rpx; }
	.ellipsis { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.course-name { padding-right: 180rpx; color: #22232A; font-size: 30rpx; line-height: 42rpx; font-weight: 800; }
	.benefit-price-box { position: absolute; top: 22rpx; right: 22rpx; display: flex; align-items: center; }
	.benefit-price-label { margin-right: 8rpx; padding: 4rpx 8rpx; border-radius: 7rpx; background: #FF541A; color: #FFF; font-size: 18rpx; }
	.benefit-price-currency { margin-right: 4rpx; color: #F54718; font-size: 22rpx; font-weight: 800; }
	.benefit-price-value { color: #F54718; font-size: 38rpx; font-weight: 900; }
	.tag-row { display: flex; margin-top: 12rpx; overflow: hidden; }
	.tag { flex-shrink: 0; margin-right: 8rpx; padding: 5rpx 12rpx; border-radius: 8rpx; background: #F2F2F4; color: #777984; font-size: 20rpx; line-height: 26rpx; }
	.tag.primary { background: #FFF0E7; color: #FF541A; }
	.course-meta { margin-top: 12rpx; color: #84858E; font-size: 22rpx; line-height: 32rpx; white-space: nowrap; }
	.store-text { margin-top: 5rpx; color: #A0A1A9; font-size: 21rpx; line-height: 30rpx; }
	.price-row { display: flex; height: 58rpx; margin-top: 7rpx; align-items: center; }
	.price-label { margin-right: 8rpx; padding: 4rpx 8rpx; border-radius: 7rpx; background: #FF541A; color: #FFF; font-size: 18rpx; }
	.currency { margin-right: 4rpx; color: #F54718; font-size: 22rpx; font-weight: 800; }
	.price { color: #F54718; font-size: 38rpx; font-weight: 900; }
	.origin-price { margin-left: 8rpx; color: #B1B2B9; font-size: 20rpx; text-decoration: line-through; }
	.buy-btn { display: flex; min-width: 118rpx; height: 58rpx; margin-left: auto; padding: 0 20rpx; align-items: center; justify-content: center; border-radius: 29rpx; background: #FF541A; color: #FFF; font-size: 23rpx; font-weight: 700; box-sizing: border-box; }
	.buy-btn.disabled { background: #C9CAD0; }
	.empty { display: flex; min-height: 560rpx; flex-direction: column; align-items: center; justify-content: center; color: #999AA2; font-size: 26rpx; }
	.empty > text { margin-top: 24rpx; }
	.reset-btn { margin-top: 28rpx; padding: 14rpx 34rpx; border: 1rpx solid #FF541A; border-radius: 32rpx; color: #FF541A; }
	.loading-text { padding: 18rpx 0 34rpx; color: #A5A6AD; text-align: center; font-size: 22rpx; }
</style>
