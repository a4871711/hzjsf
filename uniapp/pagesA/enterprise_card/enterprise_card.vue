<template>
  <view class="page">
    <view class="summary"><view><text class="count">{{summary.pending || 0}}</text><text>张待生效</text></view><view><text class="count dark">{{summary.given || 0}}</text><text>张已转赠</text></view></view>
    <view class="notice">待生效卡转赠成功后，为接收方开通或叠加会员时长。</view>
    <view class="tabs"><view v-for="tab in tabs" :key="tab.key" :class="{active: view === tab.key}" @click="switchTab(tab.key)">{{tab.title}}（{{summary[tab.key] || 0}}）</view></view>
    <view v-for="card in rows" :key="card.id" class="card" @click="open(card)">
      <view class="card-head"><view class="card-icon">企</view><view class="card-title"><text class="title">企业团购卡</text><text>{{card.days}}天</text></view><text class="status">{{view === 'received' ? '已到账' : Number(card.status) === 0 ? '待生效' : '已转赠'}}</text></view>
      <view class="line"><text>卡号</text><text class="value">{{card.cardNo}}</text></view>
      <view class="line"><text>来源订单</text><text class="value">{{card.orderNo}}</text></view>
      <view class="line"><text>可用门店</text><text class="value">{{card.storeNames || '—'}}</text></view>
      <view v-if="Number(card.status) === 1">
        <view class="line"><text>{{view === 'received' ? '赠送人' : '接收人'}}</text><text class="value">{{view === 'received' ? card.ownerName : card.recipientName}}（ID：{{view === 'received' ? card.ownerId : card.recipientId}}）</text></view>
        <view class="line"><text>转赠时间</text><text class="value">{{card.transferredAt}}</text></view>
        <view class="line"><text>到账后到期日</text><text class="value orange">{{card.newValidityDate}}</text></view>
      </view>
      <view class="actions"><view class="button">{{Number(card.status) === 0 ? '转赠' : '查看详情'}}</view></view>
    </view>
    <view v-if="error" class="empty" @click="load(true)">{{error}} · 点击重试</view>
    <view v-else-if="!loading && !rows.length" class="empty">{{view === 'pending' ? '暂无待生效企业团购卡' : '暂无记录'}}</view>
    <view class="more" v-if="loading || rows.length < total" @click="load(false)">{{loading ? '加载中...' : '加载更多'}}</view>
  </view>
</template>
<script>
import { getEnterpriseCards } from '@/api/enterprise-card';
export default {
  data() { return { view: 'pending', tabs: [{key: 'pending', title: '待生效'}, {key: 'given', title: '已转赠'}, {key: 'received', title: '已收到'}], summary: {}, rows: [], page: 1, total: 0, loading: false, error: '', seq: 0 }; },
  onLoad(options) { if (['pending', 'given', 'received'].includes(options.view)) this.view = options.view; },
  onShow() { this.load(true); },
  onUnload() { this.seq++; },
  onReachBottom() { this.load(false); },
  onPullDownRefresh() { this.load(true).finally(() => uni.stopPullDownRefresh()); },
  methods: {
    switchTab(view) { if (view === this.view) return; this.view = view; this.load(true); },
    async load(reset) {
      if (!reset && (this.loading || this.rows.length >= this.total)) return;
      const seq = ++this.seq; const page = reset ? 1 : this.page + 1;
      if (reset) { this.rows = []; this.page = 1; this.total = 0; }
      this.loading = true; this.error = '';
      try { const data = await getEnterpriseCards({view: this.view, page, limit: 10});
        if (seq !== this.seq) return; this.rows = reset ? data.list : this.rows.concat(data.list); this.total = data.total; this.page = page; this.summary = data.summary || {};
      } catch (e) { if (seq === this.seq) this.error = e.message || '加载失败'; }
      finally { if (seq === this.seq) this.loading = false; }
    },
    open(card) { uni.navigateTo({url: '/pagesA/enterprise_card_transfer/enterprise_card_transfer?id=' + card.id}); }
  }
};
</script>
<style scoped>
.page{min-height:100vh;background:#f7f8fa;padding:28rpx;box-sizing:border-box;color:#20232b}.summary{display:flex;justify-content:space-around;background:white;border-radius:24rpx;padding:30rpx}.summary>view{display:flex;align-items:baseline;gap:8rpx;font-size:26rpx;color:#777}.count{font-size:50rpx;font-weight:700;color:#ff7a2f}.dark{color:#252830}.notice{background:#fff1de;color:#8b571c;padding:24rpx;border-radius:18rpx;font-size:25rpx;line-height:1.6;margin-top:22rpx}.tabs{display:flex;justify-content:space-between;font-size:27rpx;padding:32rpx 0}.tabs>view{padding-bottom:12rpx;color:#888}.tabs .active{color:#ff7a2f;border-bottom:5rpx solid #ff7a2f}.card{background:white;border-radius:24rpx;margin-bottom:22rpx;padding:26rpx}.card-head{display:flex;align-items:center;margin-bottom:22rpx}.card-icon{background:#fff0e6;color:#ff7a2f;font-size:38rpx;font-weight:700;padding:16rpx;border-radius:15rpx}.card-title{flex:1;padding-left:20rpx;font-size:26rpx}.card-title text{display:block}.title{font-size:32rpx;font-weight:600;margin-bottom:7rpx}.status{font-size:23rpx;background:#fff1de;border-radius:30rpx;padding:8rpx 17rpx;color:#af650c}.line{display:flex;justify-content:space-between;gap:18rpx;font-size:24rpx;line-height:1.8;color:#84878d;margin-top:6rpx}.line>text:first-child{flex-shrink:0}.value{text-align:right;word-break:break-all;color:#4b5059}.orange{color:#ff7a2f}.actions{display:flex;justify-content:flex-end;margin-top:18rpx}.button{background:#ff7a2f;color:white;border-radius:36rpx;padding:14rpx 42rpx;font-size:27rpx}.empty,.more{text-align:center;color:#999;padding:50rpx 12rpx;font-size:28rpx}
</style>
