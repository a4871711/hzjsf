<template>
	<view class="home">
		<!-- 自定义标题导航栏开始 -->
		<u-navbar placeholder title="矢历健身" :safeAreaInsetTop="true">
			<view class="u-nav-slot" slot="left">
				<view class="qrcode" style=" background: #e15b00;padding:6rpx;border-radius: 10rpx;text-align: center;"
					@click="goCode">
					<image src="/static/image/index_ewm.png" alt=""
						style="width: 60rpx;height: 60rpx;border-radius: 10rpx;" />
					<!-- <view style="font-size: 14rpx;color: #fff;">开门码</view> -->
				</view>
				<!-- <view style="writing-mode: vertical-rl; font-size: 28rpx; font-weight: 700;">开门码</view> -->
				<view style="margin-left: 10rpx; font-size: 30rpx; font-weight: 700;">开门码</view>
			</view>
		</u-navbar>
		<!-- 自定义标题导航栏结束 -->

		<!-- 轮播 -->
		<view>
			<swiper class="my-swiper" circular :indicator-dots="indicatorDots" :autoplay="autoplay" :interval="interval"
				:duration="duration">
				<swiper-item v-for="(item, index) in imageList" :key="index">
					<view class="swiper-item">
						<image class="banner" :src="item" @click="previewSwiperImg(index)"></image>
					</view>
				</swiper-item>
			</swiper>
		</view>

		<!-- 核销 -->
		<view class="section flex">
			<!-- 	<view class="section-one flex_1">
				<view class="one-wrap flex_col_center" @click="config.path('/pagesA/open_code/open_code')">
					<image src="/static/image/index_ewm.png" alt="" class="ewm" />
					<view class="txt">开门码</view>
				</view>
			</view> -->

			<view class="section-two flex_a flx">
				<view class="img-txt flex">
					<image src="/static/image/index_mt.png" alt="" class="mt" />
					<view class="txt" @click="toWriteOff(1)">美团核销</view>
				</view>
				<view class="line"></view>
				<view class="img-txt flex">
					<image src="/static/image/index_dy.png" alt="" class="dy" />
					<view class="txt" @click="toWriteOff(2)">抖音核销</view>
				</view>
			</view>
		</view>

        <view class="invite-entry" hover-class="invite-entry-pressed" @click="config.path('/pagesA/invite/invite')">
            <text class="invite-entry-title">邀请好友有礼</text>
            <view class="invite-entry-action"><text>去邀请</text><text class="invite-entry-arrow">›</text></view>
        </view>

		<!-- 限时秒杀(空数组不渲染) -->
		<view class="flash-box" v-if="flashSaleList.length">
			<flash-sale-card :list="flashSaleList" @buy="onFlashBuy" @more="onFlashMore" @expired="onFlashExpired"></flash-sale-card>
		</view>

		<!-- 秒杀确认弹窗:确认商品信息+勾选对应协议后才下单 -->
		<u-popup :show="flashConfirmShow" :round="15" mode="bottom" @close="closeFlashConfirm">
			<view class="flash-confirm">
				<view class="fc-name">{{ flashConfirmItem.productName || '--' }}</view>
				<view class="fc-price-row">
					<text class="fc-label">秒杀价</text>
					<text class="fc-flash"><text class="fc-sym">¥</text>{{ flashPrice(flashConfirmItem.flashSalePrice) }}</text>
					<text class="fc-origin" v-if="flashConfirmItem.originPrice != null">¥{{ flashPrice(flashConfirmItem.originPrice) }}</text>
				</view>
				<view class="tips-txt">
					<u-checkbox-group activeColor="#DD541A">
						<u-checkbox :checked="flashChecked" shape="circle" activeColor="#DD541A" size="15" labelSize="13"
							label="我已阅读并同意" @change="getFlashChecked"></u-checkbox><text class="text_red"
							@click="config.path('/pagesA/agreement/agreement?type=0')">《用户协议》</text>、<text
							class="text_red" v-if="flashConfirmItem.bizType == 3"
							@click="config.path('/pagesA/agreement/agreement?type=7')">《权益会员协议》</text><text
							class="text_red" v-else
							@click="config.path('/pagesA/agreement/agreement?type=2')">《矢历连续包月协议》</text>
					</u-checkbox-group>
				</view>
				<view class="fc-btn" @click="confirmFlashBuy">确认支付 ¥{{ flashPrice(flashConfirmItem.flashSalePrice) }}</view>
			</view>
		</u-popup>

        <view class="vip-box" @click="config.path('/pagesA/coupon_pack/coupon_pack?storeAddrId=' + (myStore.storeAddrId || ''))">
            <view class="index-title flex_s">
                <view>优惠券包</view>
                <view class="grey">查看并购买 ›</view>
            </view>
        </view>

		<!-- vip -->
		<view class="vip-box">
			<view class="index-title flex_s">
				<view>VIP会员</view>
				<view class="grey" @click="switchTab">
					<text>全国{{total}}家门店适用</text>
					<image src="/static/image/index_more.png" alt="" class="qh" />
				</view>
			</view>
			<!-- 会员卡组件 -->
			<vip-card :card-list="cardList" :storeId="myStore.storeId"></vip-card>
		</view>

		<!-- VIP权益卡(独立于会员卡的可购买权益卡商品) -->
		<view class="vip-box" v-if="benefitCardList.length">
			<view class="index-title flex_s">
				<view>VIP权益卡</view>
			</view>
			<vip-benefit-card :card-list="benefitCardList" :storeId="myStore.storeId"
				:storeAddrId="myStore.storeAddrId"></vip-benefit-card>
		</view>

		<!-- 我的门店 -->
		<view class="mystore">
			<view class="index-title flex_s">
				<view>我的门店</view>
				<view class="grey" @click="config.path('/pagesA/select_store/select_store?type=1')">
					<text>切换门店</text>
					<image src="/static/image/index_qh.png" alt="" class="qh" />
				</view>
			</view>
			<view class="store-wrap">
				<view class="scroll-box">
					<scroll-view class="scroll-view" scroll-x="true">
						<view class="scroll-view-item" v-for="(item, index) in myStore.storeImgUrl" :key="index">
							<image :src="item" class="image" @click="previewImage(index)"></image>
						</view>
					</scroll-view>

					<view class="store-block">
						<view class="block-01 flex" @click="toShopDetail(myStore.storeId)">
							<image src="/static/image/index_01.png" alt="" class="icon01" />
							<text>{{myStore.storeName}}</text>
						</view>
						<view class="flex">
							<view class="block-02" @click="toShopDetail(myStore.storeId)">
								{{myStore.storeStatus == 1 ? '营业中':'暂停营业'}}{{myStore.hours || '24小时营业'}}
							</view>
							<view class="font_size_26 block-02 marg_left_20">实时人数：{{myStore.onlineUser || 0}}</view>
						</view>
						<view class="block-03 flex_s" @click="openMap">
							<view class="flex_1">
								<u-icon name="map" size="12"></u-icon>
								<text>{{myStore.storeAddrDetail}}</text>
							</view>
							<view class="flex_1">
								<text>距您{{myStore.distance}}km</text>
								<image src="/static/image/index_wz.png" alt="" class="index_wz" />
							</view>
						</view>
					</view>
				</view>
			</view>
		</view>




		<u-modal :show="showModal" title="提示" content='请先开启授权位置信息' @confirm="authorizedLocation()"></u-modal>
	</view>
</template>

<script>
	import VipCard from '@/components/vip-card.vue';
	import VipBenefitCard from '@/components/vip-benefit-card.vue';
	import FlashSaleCard from '@/components/flash-sale-card/flash-sale-card.vue';

	import {
		getSwiper,
		getMyStore,
		getfitCardList,
		getStoreCount,
		getVipCardList,
		flashSaleCurrent,
		buyVipCard,
	} from '@/api/index'
	import {
		createOrder,
		Wxpay
	} from '@/api/my.js'
	export default {
		components: {
			VipCard,
			VipBenefitCard,
			FlashSaleCard,
		},
		data() {
			return {
				navBarHeight: 0,
				indicatorDots: true,
				autoplay: true,
				interval: 3000,
				duration: 500,
				imageList: [], //轮播
				cardList: [], // vip卡片列表
				benefitCardList: [], // VIP权益卡列表
				flashSaleList: [], // 限时秒杀商品列表
				flashBuying: false, // 抢购防抖:下单/支付进行中禁止重复点击
				flashConfirmShow: false, // 秒杀确认弹窗
				flashConfirmItem: {}, // 弹窗展示的秒杀商品
				flashChecked: false, // 秒杀协议勾选(每次打开弹窗重置)
				myStore: {}, //我的门店
				latitude: '',
				longitude: '',
				total: 1, //门店总数
				showModal: false,
			}
		},
		onLoad() {
			//this.init();		

			// let capsule = wx.getMenuButtonBoundingClientRect(); // 获取胶囊信息
			// let capsuleHeight =  capsule.height;   //胶囊按钮的高度
			// let top =  capsule.top;   // 胶囊按钮距离顶部的距离
			// let statusBarHeight = 0;  // 状态栏高度
			// wx.getSystemInfo({   //获取状态栏信息
			// 	success:res=>{
			// 		statusBarHeight = res.statusBarHeight
			// 	}
			// }) 
			// // 导航栏高度=状态栏高度+胶囊按钮的高度+（胶囊按钮距离顶部的距离-状态栏的高度）*2。
			// this.navHeight = statusBarHeight + capsuleHeight + (top - statusBarHeight);

			//  console.log('navHeight==',navHeight)

		},
		onHide() {
			this.show = false;
		},
		onShow() {
			this.init();
		},
		methods: {
			authorizedLocation() {
				this.showModal = false
				this.common.againGetMyLocation(this)
			},
			// 进入二维码判断定位权限
			goCode() {
				this.common.getMyLocation(this).then((res) => {
					this.$store.commit('latilongi', {
						latitude: res.latitude,
						longitude: res.longitude
					})
					this.showModal = false;
					this.config.path('/pagesA/open_code/open_code')
				}).catch((e) => {
					this.showModal = true;
				});
			},
			// 获取当前位置
			async init() {
				this.getSwiper();
				this.getVipBenefitCardList();
				await this.common.getMyLocation(this).then((res) => {
					this.$store.commit('latilongi', {
						latitude: res.latitude,
						longitude: res.longitude
					})
					// console.log(this.$store.state.latilongi.latitude,this.$store.state.latilongi.longitude,'金纬度')
					if (res.errMsg === "getLocation:ok") {
						this.latitude = this.$store.state.latilongi.latitude;
						this.longitude = this.$store.state.latilongi.longitude;
						// if(this.$store.state.token){
						// 	this.getMyStore();
						// }
					}
				}).catch((e) => {

				});

				this.getMyStore();
			},
			// 跳转核销
			toWriteOff(type) {
				this.config.path('/pagesA/write_off/write_off?type=' + type);
			},
			// VIP权益卡列表(公开,取上架商品;后端按购买人数算动态价 currentPrice)
			getVipBenefitCardList() {
				getVipCardList({
					page: 1,
					limit: 6
				}).then((res) => {
					let page = res.data || {};
					this.benefitCardList = page.list || [];
				}).catch(() => {
					this.benefitCardList = [];
				});
			},
			// 首页轮播
			getSwiper() {
				getSwiper({
					advType: 1
				}).then((res) => {
					this.imageList = res.data.map((item) => {
						return item.advMainImg
					})
				});
			},
			// 首页门店
			getMyStore() {
				let data = {
					offset: 0,
					limit: 1,
					userLng: this.longitude,
					userLat: this.latitude
				}
				getMyStore(data).then((res) => {
					let store = res.data[0];
					store.storeImgUrl = store.storeImgUrl.split(',').map(url => url.trim());
					store.distance = parseFloat((store.distance / 1000).toFixed(2));
					this.myStore = store
					this.getfitCardList(store.storeAddrId);
					this.getFlashSale(store.storeAddrId);
					this.getStoreCount(this.latitude, this.longitude)
				});
			},
			// 限时秒杀:按当前门店拉取进行中/预热的秒杀商品(公开接口,空数组则不渲染秒杀区)
			getFlashSale(storeAddrId) {
				flashSaleCurrent({
					storeAddrId: storeAddrId
				}).then((res) => {
					this.flashSaleList = res.data || [];
				}).catch(() => {
					this.flashSaleList = [];
				});
			},
			// 倒计时归零(预热转开抢/进行中结束):重拉最新秒杀状态
			onFlashExpired() {
				if (this.myStore && this.myStore.storeAddrId) {
					this.getFlashSale(this.myStore.storeAddrId);
				}
			},
			// 抢购入口:先弹确认弹窗(商品+对应协议),勾选协议后才走下单
			onFlashBuy(item) {
				if (!item) return;
				const bizType = Number(item.bizType);
				if (bizType === 1) {
					let url = '/pagesA/private_course_detail/private_course_detail?id=' + item.productId +
						'&marketingType=2&marketingActivityId=' + item.activityId;
					if (this.myStore && this.myStore.storeAddrId) url += '&storeId=' + this.myStore.storeAddrId;
					uni.navigateTo({ url });
					return;
				}
				if (bizType !== 2 && bizType !== 3) {
					this.config.Toast('该商品暂不支持购买');
					return;
				}
				if (this.flashBuying) return;
				this.flashConfirmItem = item;
				this.flashChecked = false;
				this.flashConfirmShow = true;
			},
			// 秒杀协议勾选状态
			getFlashChecked(val) {
				this.flashChecked = val;
			},
			closeFlashConfirm() {
				this.flashConfirmShow = false;
			},
			// 弹窗确认:校验协议后按 bizType 分发原下单流,透传 flashSaleActivityId,价格用秒杀价
			confirmFlashBuy() {
				if (!this.flashChecked) {
					this.config.Toast('请先同意协议！');
					return;
				}
				if (this.flashBuying) return;
				const item = this.flashConfirmItem;
				this.flashConfirmShow = false;
				if (Number(item.bizType) === 2) {
					this.buyFlashFitCard(item);
				} else {
					this.buyFlashVipCard(item);
				}
			},
			// 秒杀价格展示(同 flash-sale-card.formatPrice)
			flashPrice(v) {
				const n = Number(v);
				if (isNaN(n)) return '0';
				return Number.isInteger(n) ? String(n) : n.toFixed(2);
			},
			// 会员卡(bizType=2):复用 /cardOrder/createOrder(card_renewal 同款下单流),带秒杀活动ID
			buyFlashFitCard(item) {
				const that = this;
				this.flashBuying = true;
				createOrder({
					paySum: item.flashSalePrice,
					fitCardId: item.productId,
					couponId: '',
					storeAddressId: this.myStore.storeAddrId,
					flashSaleActivityId: item.activityId
				}).then((res) => {
					if (res.code == 1) {
						that.flashPay(res.data.orderNo, res.data.paySum, '/pagesA/card_record/card_record');
					} else {
						that.flashBuying = false;
					}
				}).catch((e) => {
					that.flashBuying = false;
					that.config.Toast((e && e.message) || '下单失败');
				});
			},
			// 权益卡(bizType=3):复用 /vipCard/buy(vip_card_detail 同款下单流),带秒杀活动ID
			buyFlashVipCard(item) {
				const that = this;
				this.flashBuying = true;
				buyVipCard({
					vipCardId: item.productId,
					storeId: this.myStore.storeId,
					storeAddrId: this.myStore.storeAddrId,
					flashSaleActivityId: item.activityId
				}).then((res) => {
					that.flashPay(res.data.orderNo, res.data.paySum, '/pagesA/my_benefits/my_benefits');
				}).catch((e) => {
					that.flashBuying = false;
					that.config.Toast((e && e.message) || '下单失败');
				});
			},
			// 统一支付:复用 /wx/proPay 取调起参数 → 微信支付(与会员卡/权益卡现有流程一致)
			flashPay(orderNo, paySum, successUrl) {
				const that = this;
				Wxpay({
					orderNo: orderNo,
					paySum: paySum
				}).then((r) => {
					if (r.code == 1) {
						uni.requestPayment({
							appId: r.params.appId,
							nonceStr: r.params.nonceStr,
							package: r.params.package,
							paySign: r.params.paySign,
							signType: r.params.signType,
							timeStamp: r.params.timeStamp,
							success: () => {
								that.flashBuying = false;
								that.config.Toast('抢购成功');
								setTimeout(() => {
									uni.redirectTo({
										url: successUrl
									});
								}, 1000);
							},
							fail: () => {
								that.flashBuying = false;
								that.config.Toast('支付已取消');
							}
						});
					} else {
						that.flashBuying = false;
						that.config.Toast(r.msg || '发起支付失败');
					}
				}).catch(() => {
					that.flashBuying = false;
					that.config.Toast('发起支付失败');
				});
			},
			// 秒杀中的私教商品可在私教课程页继续浏览
			onFlashMore() {
				this.goPrivateCourses();
			},
			goPrivateCourses() {
				uni.switchTab({ url: '/pages/private_course/private_course' });
			},
			// 门店数量
			getStoreCount(latitude, longitude) {
				let data = {
					page: 1,
					limit: 10,
					userLat: latitude,
					userLng: longitude,
				}
				getStoreCount(data).then((res) => {
					this.total = res.total
					this.$store.state.total = res.total;
				});
			},
			// vip会员套餐(首页只展示非权益卡:cardNature != 1;权益类型会员卡只在权益卡详情页出现)
			getfitCardList(storeAddrId) {
				let data = {
					storeId: storeAddrId
					// cardType:3
				}
				getfitCardList(data).then((res) => {
					let list = (res.data || []).filter((item) => Number(item.cardNature) !== 1);
					list = list.slice(0, 3);
					this.cardList = list.map((item) => {
						return {
							...item,
							cardPrice: item.cardPrice
						}
					});
				});
			},
			// 图片预览
			previewImage(index) {
				let storeImgUrl = this.myStore.storeImgUrl
				uni.previewImage({
					current: index,
					urls: storeImgUrl
				});
			},
			// 轮播图预览
			previewSwiperImg(index) {
				uni.previewImage({
					current: index,
					urls: this.imageList
				});
			},
			toShopDetail(storeId) {
				this.config.path('/pagesA/shop_detail/shop_detail?id=' + storeId)
			},
			// 打开地图导航
			openMap() {
				const that = this;
				uni.openLocation({
					latitude: +that.myStore.latitude,
					longitude: +that.myStore.longitude,
					name: that.myStore.storeName,
					success() {
						console.log('导航已启动');
					},
					fail(error) {
						console.error('调用地图失败：', error);
					}
				});
			},
			// 跳门店
			switchTab() {
				uni.switchTab({
					url: '/pages/shop/shop'
				});
			}
		}
	}
</script>

<style scoped lang="scss">
	.home {
		width: 750rpx;
		margin: 0 auto;
		padding: 40rpx;
		box-sizing: border-box;

		.u-nav-slot {
			display: flex;
			align-items: center;
		}

		.qrcode {
			width: 70rpx;
			height: 70rpx;
			display: flex;
			justify-content: center;
			align-items: center;
		}
	}

	.my-swiper {
		width: 100%;
		height: 308rpx;
	}

	.banner {
		width: 100%;
		height: 308rpx;
		border-radius: 20rpx;
	}

	/* 指示点颜色与位置 */
	:deep(.uni-swiper-dot) {
		background: #E15B00 !important;
		opacity: 0.3;
	}

	:deep(.uni-swiper-dot-active) {
		background: #E15B00 !important;
		opacity: 1;
	}

	:deep(.wx-swiper-dot) {
		background: #E15B00 !important;
		opacity: 0.3;
	}

	:deep(.wx-swiper-dot-active) {
		background: #E15B00 !important;
		opacity: 1;
	}

	:deep(.uni-swiper-dots-horizontal) {
		top: 284rpx !important;
		left: 25rpx !important;
		transform: translate(0%) !important;
		text-align: left;
		height: 0rpx;
	}

	:deep(.wx-swiper-dots-horizontal) {
		top: 284rpx !important;
		left: 25rpx !important;
		transform: translate(0%) !important;
		text-align: left;
		height: 0rpx;
	}

    .invite-entry {
        display: flex;
        align-items: center;
        justify-content: space-between;
        padding: 26rpx 28rpx;
        margin-bottom: 28rpx;
        border-radius: 16rpx;
        background: #FFF2E8;
        color: #DD541A;
    }
    .invite-entry-title { font-size: 32rpx; font-weight: 600; }
    .invite-entry-action { display: flex; align-items: center; font-size: 28rpx; flex-shrink: 0; }
    .invite-entry-arrow { margin-left: 12rpx; font-size: 36rpx; }
    .invite-entry-pressed { background: #FFE5D2; }

	/* 核销 */
	.section {
		height: 113rpx;
		background: #F5F5F5;
		border-radius: 20rpx;
		margin-top: 43.46rpx;
		padding: 16rpx;
		box-sizing: border-box;
		margin-bottom: 38.41rpx;

		.section-one {
			width: 88rpx;
			height: 88rpx;
			background: #EBCAB4;
			border-radius: 13rpx;

			.one-wrap {
				width: 79rpx;
				height: 79rpx;
				background: #E15B00;
				border-radius: 13rpx;

				.ewm {
					width: 35.38rpx;
					height: 35.38rpx;
					margin-bottom: 8rpx;
					margin-top: 10rpx;
				}

				.txt {
					font-size: 18.85rpx;
					color: #fff;
				}
			}
		}

		.section-two {
			.line {
				width: 1rpx;
				height: 29rpx;
				background: #999999;
			}

			.img-txt {
				.mt {
					width: 57.61rpx;
					height: 35.38rpx;
					margin-right: 11rpx;
				}

				.dy {
					width: 31.33rpx;
					height: 36.39rpx;
					margin-right: 18rpx;
				}

				.txt {
					font-size: 24rpx;
					font-weight: 800;
				}
			}
		}

	}

	// 公共标题
	.index-title {
		font-size: 30.32rpx;
		color: #000;
		font-weight: 800;
		margin-bottom: 38.41rpx;

		.qh {
			width: 21.23rpx;
			height: 18.19rpx;
			margin-left: 19.2rpx;
		}

		.grey {
			color: #999999;
			font-size: 24.26rpx;
			font-weight: 500;
		}

		.icon-arrow {
			width: 15rpx;
			height: 15rpx;
			margin: 20rpx 0 20rpx 30rpx;
			border-top: 2rpx solid #000000;
			border-right: 2rpx solid #000000;
			transform: rotate(45deg);
		}
	}

	// 我的门店
	.mystore {
		// margin-top: 50rpx;

		.store-wrap {
			background: #FFFFFF;
			box-shadow: 0rpx 0rpx 9rpx 0rpx rgba(26, 26, 26, 0.1);
			border-radius: 20rpx;

			.scroll-box {
				.scroll-view {
					white-space: nowrap;
					width: 100%;

					.scroll-view-item {
						display: inline-block;
						width: 471rpx;
						height: 260rpx;
						margin-right: 10px;

						.image {
							width: 100%;
							height: 100%;
							border-radius: 20rpx 0rpx 0rpx 0rpx;
						}
					}
				}
			}

			.store-block {
				padding: 0 21rpx 0 25rpx;
				box-sizing: border-box;
				height: 219.34rpx;

				.block-01 {
					font-size: 34rpx;
					color: #272727;
					font-weight: bold;
					padding-top: 30rpx;

					.icon01 {
						width: 38.41rpx;
						height: 38.41rpx;
						margin-right: 6rpx;
					}
				}

				.block-02 {
					margin: 23rpx 0 26rpx 0;
					font-family: PingFang SC;
					font-weight: 500;
					font-size: 26rpx;
					color: #666666;
					line-height: 17rpx;
					padding-left: 12.13rpx;
				}

				.block-03 {
					// height: 53rpx;
					background: #FAFAFA;
					padding: 0 9rpx 0 13rpx;
					border-radius: 10rpx;
					font-size: 24.26rpx;
					color: #999999;

					.index_wz {
						width: 58.63rpx;
						height: 59.64rpx;
						margin-top: 15rpx;
					}
				}
			}
		}
	}

	.flash-box {
		margin-top: 50rpx;
	}

	/* 秒杀确认弹窗 */
	.flash-confirm {
		padding: 48rpx 40rpx 60rpx;
		box-sizing: border-box;

		.fc-name {
			font-size: 34rpx;
			font-weight: 800;
			color: #111111;
		}

		.fc-price-row {
			margin-top: 24rpx;
			display: flex;
			align-items: baseline;

			.fc-label {
				font-size: 24rpx;
				color: #999999;
				margin-right: 12rpx;
			}

			.fc-flash {
				font-size: 52rpx;
				font-weight: 900;
				color: #E15B00;
				line-height: 1;

				.fc-sym {
					font-size: 28rpx;
					font-weight: 800;
				}
			}

			.fc-origin {
				margin-left: 16rpx;
				font-size: 24rpx;
				color: #999999;
				text-decoration: line-through;
			}
		}

		.tips-txt {
			margin-top: 40rpx;
			font-size: 24rpx !important;
			color: #999999;

			.text_red {
				color: #DD541A;
			}
		}

		.fc-btn {
			margin-top: 36rpx;
			height: 88rpx;
			border-radius: 44rpx;
			background: linear-gradient(90deg, #ff8a3d 0%, #E15B00 100%);
			color: #FFFFFF;
			font-size: 32rpx;
			font-weight: 800;
			display: flex;
			align-items: center;
			justify-content: center;
		}
	}

	.vip-box {
		margin-top: 50rpx;
	}

</style>
