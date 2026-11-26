<template>
  <view class="pack-page">
    <view class="tabs">
      <view :class="{ active: tab === 0 }" @click="tab = 0">优惠券包</view>
      <view :class="{ active: tab === 1 }" @click="tab = 1">购买记录</view>
      <view @click="goCoupons">我的优惠券 ›</view>
    </view>
    <view v-if="!loggedIn" class="empty" @click="login">请先登录，点击前往登录</view>
    <view v-else>
      <view v-if="error" class="error" @click="load">{{error}}，点击重试</view>
      <view v-if="loading" class="empty">加载中…</view>
      <template v-else-if="tab === 0">
        <view v-if="pendingOrder" class="card">
          <view class="detail">{{pendingOrder.couponName}}的支付结果待确认</view>
          <button size="mini" :disabled="busy" @click="checkPayment(pendingOrder)">查询支付结果</button>
        </view>
        <view v-for="item in packs" :key="item.id" class="card">
          <view class="name">{{item.couponName}}</view>
          <view class="benefit">共{{item.packQuantity}}张优惠券</view>
          <view v-for="coupon in item.items" :key="coupon.couponId" class="coupon-item">
            <view class="coupon-name">{{coupon.couponName}} × {{coupon.quantity}}张</view>
            <view class="detail">{{discount(coupon)}} · {{Number(coupon.useThresholdAmount) > 0 ? '满' + coupon.useThresholdAmount + '元可用' : '无使用门槛'}}</view>
            <view class="detail" v-if="coupon.maxDiscountAmount">每张最高优惠{{coupon.maxDiscountAmount}}元</view>
            <view class="detail">到账后有效{{coupon.validDays}}天</view>
            <view class="detail">可用门店：{{coupon.storeNames || '全部门店'}}</view>
            <view class="detail">适用商品：{{coupon.couponSource === 'sys' ? (coupon.productNames || '按券指定范围') : (coupon.scopeType === 2 ? (coupon.productNames || '指定商品') : '会员卡与私教商品')}}</view>
          </view>
          <view class="detail">购买会员卡或私教商品时选择抵扣，是否可用以结算页面为准</view>
          <view class="original-price">原价 ¥{{item.originalPrice}}</view>
          <view class="bottom">
            <text class="price">¥{{item.salePrice}} / 包</text>
            <button class="buy" :disabled="busy" :loading="busyCouponId === item.id" @click="buy(item)">购买券包</button>
          </view>
        </view>
        <view v-if="!packs.length && !error" class="empty">暂无上架券包</view>
      </template>
      <template v-else>
        <view class="record-hint">最近50笔支付成功的购买记录</view>
        <view v-for="order in orders" :key="order.orderNo" class="card">
          <view class="name">{{order.couponName}} · {{order.packQuantity}}张</view>
          <view class="detail">¥{{order.payableAmount}} · 已付款，优惠券已到账</view>
          <view v-for="coupon in order.items" :key="coupon.couponId" class="detail">{{coupon.couponName}} × {{coupon.quantity}}张 · 到账后有效{{coupon.validDays}}天</view>
          <view class="detail">{{order.createTime}}</view>
          <view class="order-no" @click="copyOrder(order.orderNo)">{{order.orderNo}} · 点击复制</view>
        </view>
        <view v-if="!orders.length && !error" class="empty">暂无购买记录</view>
      </template>
    </view>
  </view>
</template>

<script>
import { getMyStore } from '@/api/index';
import { getCouponPacks, getCouponPackOrders, getCouponPackPurchaseStores, createCouponPackOrder, payCouponPackOrder, confirmCouponPackPayment } from '@/api/coupon-pack';
import { requestWechatPay } from '@/common/utils/private-payment';

export default {
  data() {
    return { tab: 0, packs: [], orders: [], storeOptions: [], purchaseStoreAddrId: null, loading: false, error: '', loggedIn: false,
      busy: false, busyCouponId: null, pendingOrder: null, loadVersion: 0, destroyed: false };
  },
  computed: { storeIndex() { return this.storeOptions.findIndex(store => Number(store.storeAddrId) === Number(this.purchaseStoreAddrId)); } },
  onLoad(options) { this.purchaseStoreAddrId = Number(options.storeAddrId) > 0 ? Number(options.storeAddrId) : null; },
  onShow() { this.load(); },
  onUnload() { this.destroyed = true; this.loadVersion++; },
  methods: {
    async load() {
      this.loggedIn = !!uni.getStorageSync('token');
      if (!this.loggedIn) { this.packs = []; this.orders = []; this.pendingOrder = null; return; }
      const version = ++this.loadVersion;
      this.loading = true;
      this.error = '';
      try {
        // 首页进入时沿用首页门店；其他入口沿用服务端保存的当前门店。
        let storeId = this.purchaseStoreAddrId;
        if (!storeId) {
          const current = await getMyStore({ offset: 0, limit: 1,
            userLng: this.$store.state.latilongi.longitude, userLat: this.$store.state.latilongi.latitude });
          if (version !== this.loadVersion || this.destroyed) return;
          const store = (current.data || [])[0];
          storeId = store ? Number(store.storeAddrId) : null;
        }
        const result = await Promise.all([getCouponPacks(), getCouponPackOrders(), getCouponPackPurchaseStores()]);
        if (version !== this.loadVersion || this.destroyed) return;
        this.packs = result[0] || [];
        this.orders = (result[1] || []).filter(order => Number(order.orderStatus) === 1);
        this.storeOptions = result[2] || [];
        this.purchaseStoreAddrId = storeId;
        if (this.storeIndex < 0) throw new Error('当前门店不可购买，请返回首页切换门店');
      } catch (e) {
        if (version === this.loadVersion && !this.destroyed) this.error = e.message || '加载失败';
      } finally {
        if (version === this.loadVersion && !this.destroyed) this.loading = false;
      }
    },
    discount(item) { return item.couponType === 2 ? item.discountRate + '折券' : item.discountAmount + '元优惠券'; },
    login() { uni.navigateTo({ url: '/pagesA/login/login' }); },
    goCoupons() { uni.navigateTo({ url: '/pagesA/coupon/coupon' }); },
    copyOrder(orderNo) { uni.setClipboardData({ data: orderNo }); },
    confirmBuy(item) {
      return new Promise(resolve => uni.showModal({ title: '购买优惠券包',
        content: '支付¥' + item.payableAmount + '购买【' + item.couponName + '】，合计' + item.packQuantity + '张。' + (item.items && item.items.length ? item.items.map(coupon => coupon.couponName + '×' + coupon.quantity + '张（到账后' + coupon.validDays + '天有效）').join('；') : '到账后有效' + item.validDays + '天。'),
        success: res => resolve(res.confirm), fail: () => resolve(false) }));
    },
    async buy(item) {
      if (this.busy) return;
      if (this.storeIndex < 0) { uni.showToast({ title: '请返回首页选择可购买的门店', icon: 'none' }); return; }
      this.busy = true;
      this.busyCouponId = item.id;
      try {
        // #ifndef MP-WEIXIN
        throw new Error('请在微信小程序内购买券包');
        // #endif
        const order = await createCouponPackOrder(item.id, this.purchaseStoreAddrId);
        if (this.destroyed) return;
        // 待支付订单可能采用旧售价或旧张数，付款确认必须展示原订单快照。
        if (!(await this.confirmBuy(order)) || this.destroyed) return;
        await this.makePayment(order);
      } catch (e) { this.paymentError(e); }
      finally { this.busy = false; this.busyCouponId = null; if (!this.destroyed) this.load(); }
    },
    async makePayment(order) {
      const payment = await payCouponPackOrder(order.orderNo);
      if (this.destroyed) return;
      if (!payment.paid) await requestWechatPay(payment.payParams);
      if (this.destroyed) return;
      this.pendingOrder = payment.paid ? null : order;
      // 客户端成功只触发服务端查单；券到账以验签后的微信结果为准。
      const state = payment.paid ? payment : await confirmCouponPackPayment(order.orderNo);
      if (!this.destroyed) {
        this.pendingOrder = state.paid ? null : order;
        this.tab = state.paid ? 1 : 0;
        uni.showToast({ title: state.paid ? '付款成功，优惠券已到账' : '支付待确认，请在券包页查询', icon: 'none' });
      }
    },
    async checkPayment(order) {
      if (this.busy) return;
      this.busy = true;
      try {
        const state = await confirmCouponPackPayment(order.orderNo);
        if (!this.destroyed) {
          if (state.paid) { this.pendingOrder = null; this.tab = 1; }
          uni.showToast({ title: state.paid ? '优惠券已到账' : '尚未确认付款，请稍后查询', icon: 'none' });
        }
      } catch (e) { this.paymentError(e); }
      finally { this.busy = false; if (!this.destroyed) this.load(); }
    },
    paymentError(e) {
      if (this.destroyed) return;
      const message = (e && (e.errMsg || e.message)) || '操作失败，请重新点击购买券包';
      uni.showToast({ title: /cancel/i.test(message) ? '已取消支付，可重新点击购买券包' : message, icon: 'none' });
    }
  }
};
</script>

<style lang="scss" scoped>
.pack-page { padding: 24rpx; background: #f7f7f7; min-height: 100vh; box-sizing: border-box; }
.tabs { display: flex; justify-content: space-around; padding: 24rpx 0; margin-bottom: 20rpx; background: #fff; border-radius: 16rpx; font-size: 27rpx; }
.active { color: #dd541a; font-weight: bold; }
.card { background: #fff; padding: 28rpx; margin-bottom: 24rpx; border-radius: 20rpx; }
.name { font-size: 32rpx; font-weight: bold; margin-bottom: 18rpx; }
.original-price { color: #999; text-decoration: line-through; font-size: 26rpx; margin-top: 24rpx; }
.coupon-item { border-top: 1px solid #f0f0f0; padding: 18rpx 0; }
.coupon-name { font-size: 28rpx; font-weight: bold; }
.benefit { color: #dd541a; font-size: 34rpx; font-weight: bold; margin-bottom: 18rpx; }
.detail { font-size: 25rpx; color: #666; margin: 12rpx 0; line-height: 1.6; }
.bottom { display: flex; align-items: center; justify-content: space-between; margin-top: 24rpx; }
.price { color: #dd541a; font-size: 34rpx; font-weight: bold; }
.buy { background: #dd541a; color: #fff; font-size: 26rpx; border-radius: 40rpx; margin: 0; }
.buy[disabled] { background: #e0a58b; color: #fff; }
.order-no { font-size: 22rpx; color: #999; word-break: break-all; margin-top: 12rpx; }
.record-hint, .empty { padding: 30rpx 0; font-size: 26rpx; color: #888; text-align: center; }
.error { padding: 24rpx; color: #b95600; background: #fff4e6; border-radius: 12rpx; font-size: 26rpx; }
</style>
