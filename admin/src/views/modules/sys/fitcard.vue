<template>
  <div>
    <el-radio-group v-model="cardSection" style="margin-bottom: 20px">
      <el-radio-button label="cards">会员卡</el-radio-button>
      <el-radio-button label="coupons">优惠券</el-radio-button>
    </el-radio-group>
    <coupon-pack-manager ref="couponPacks" :active="cardSection === 'coupons'" @card="openMembershipForm" />
    <div v-show="cardSection === 'cards'">
    <r-search ref="search" :searchData="searchData" :searchForm="searchForm" :searchHandle="searchHandle" />
    <r-table
      :isSelection="false"
      :isHandle="true"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      :tableHandles="tableHandles"
      @refresh="page()" />
    </div>
    <r-form labelWidth="150px" :isHandle="true" :formRules="formRules" :formCols="formCols" :formHandle="formHandle" :formData="formData" ref="elForm" :inline="false" dialogWidth="700px" />

  </div>
</template>

<script>
import CouponPackManager from './coupon-pack-manager.vue';
export default {
  components: { CouponPackManager },
  data() {
    var checkPhone = (rule, value, callback) => {
      if (!value) {
        return callback(new Error('手机号不能为空'));
      } else {
        const reg = /^1[3|4|5|7|8][0-9]\d{8}$/
        if (reg.test(value)) {
          callback();
        } else {
          return callback(new Error('请输入正确的手机号'));
        }
      }
    };
    return {
      tableLoading: false,
      cardSection: 'cards',
      editingCardNature: 0,
      editingCardType: '',
      searchData: {
	  	cardName:'',
        status:''
      },
      searchForm: [
	  	{ type: "input", placeholder: "卡名称", prop: "cardName", width: 200 },
        { type: "select", placeholder: "状态", prop: "status", width: 200, options:[
			{value: 1, label: '上架'},
			{value: 2, label: '下架'}
		] },
      ],
      searchHandle: [
        {
          label: "搜索",
          type: "primary",
          handle: e => this.getData()
        },
      ],
      tableHandles: [
        {
          label: "添加",
          type: "primary",
          handle: e => {this.elFormVisible()} ,
		  isShow: e => this.checkBtn('sys:fitcard:save')
        }
      ],
      tableData: [],
      tableCols: [
        { label: "ID", prop: "fitCardId" },
        { label: "卡片类型", prop: "ctName" },
        { label: "卡片分类", prop: "cardNature", formatter: e => { return e.cardNature == 2 ? '企业卡' : e.cardNature == 1 ? '权益卡' : '普通卡' } },
        { label: "卡名称", prop: "cardName" },
        { label: "单价", prop: "cardPrice" },
        { label: "新人价", prop: "newUserPrice" },
        { label: "学生价", prop: "studentPrice" },
        { label: "原价", prop: "costPrice" },
        { label: "有效天数", prop: "validity" },
        { label: "次卡次数", prop: "useCount" },
        { label: "自动续费", prop: "autoPay", formatter: e => { return e.autoPay > 0 ? '是' : '否' } },
        { label: "卡片备注", prop: "cardRule" },
		{
			label: '状态',
			type: "switch",
			prop: 'status',
			values: [1, 2],
			change: (row) => this.changeStatus(row),
			isDisabled: e => !this.checkBtn('sys:fitcard:status')
		},
        { label: "创建时间", prop: 'createdDate', formatter: e => { return this.parseTime(e.createdDate) } },
        {
          label: "操作",
          type: "button",
          width: 260,
          btnList: [
            {
              label: "编辑",
              type: "success",
              size: "mini",
              icon: "el-icon-edit",
              handle: (row) => this.elFormDetail(row),
			  isShow: e => this.checkBtn('sys:fitcard:update')
            },
            {
              label: "删除",
              type: "danger",
              size: "mini",
              icon: "el-icon-delete",
              handle: (row) => this.del(row),
			  isShow: e => this.checkBtn('sys:fitcard:delete')
            }
          ]
        },
      ],
      pagination: { limit: 10, offset: 1, total: 1 },
      formData: {
        fitCardId: '',
		cardName: '',
        cardType: "",
		cardNature: 0,
		cardPrice: '',
		newUserPrice: '',
        studentPrice: '',
        renewalPlanId: '',
		costPrice: '',
		validity: '',
		useCount: '',
		autoPay: 0,
		storeAddrIds: [],
		showStoreAddrIds: [],
		nextPriceTitle: '',
		nextPrice: '',
		nextPriceTitle2: '',
		nextPrice2: '',
		nextPriceTitle3: '',
		nextPrice3: '',
		cardRule: '',
		status: 1
      },
      formCols: [
        { type: "select", label: "卡片类型", width: 350, prop: "cardType", change: value => this.selectCouponType(value), options: [
			{value: 0, label: '月卡'},
			{value: 1, label: '季卡'},
			{value: 2, label: '半年卡'},
			{value: 3, label: '年卡'},
			{value: 10, label: '次卡'},
            {value: 'coupon', label: '优惠券'}
		] },
		{ type: "radio", label: "卡片分类", width: 480, prop: "cardNature", change: value => { if (value === 3) this.selectCouponType('coupon'); }, radios: [
			{value: 0, label: '普通卡'},
			{value: 1, label: '权益卡'},
			{value: 2, label: '企业卡'},
            {value: 3, label: '优惠券'}
		] },
        { type: "input", label: "卡名称", width: 350, prop: "cardName" },
        { type: "input", label: "单价", width: 350, prop: "cardPrice" },
        { type: "input", label: "新人价", width: 350, prop: "newUserPrice" },
        { type: "input", label: "学生价", width: 350, prop: "studentPrice", placeholder: "留空不启用，认证有效期间享受" },
        { type: "input", label: "原价", width: 350, prop: "costPrice" },
        { type: "input", label: "有效天数", width: 350, prop: "validity" },
        { type: "input", label: "次卡次数", width: 350, prop: "useCount" },
        { type: "radio", label: "自动续费", width: 350, prop: "autoPay", radios: [
			{value: 0, label: '否'},
			{value: 1, label: '一级'},
			{value: 2, label: '二级'},
			{value: 3, label: '三级'}
		]  },
        { type: "input", label: "签约续费模板", prop: "renewalPlanId", width: 350, placeholder: "请输入微信续费模板 ID" },
		{ type: "select", label: "可用门店", width: 350, prop: "storeAddrIds", multiple: true },
		{ type: "select", label: "可见门店", width: 350, prop: "showStoreAddrIds", multiple: true },
        { type: "input", label: "一级起月份", placeholder:'英文逗号分隔，如：1,2,3', width: 350, prop: "nextPriceTitle" },
        { type: "input", label: "一级起价格", width: 350, prop: "nextPrice" },
        { type: "input", label: "二级起月份", placeholder:'英文逗号分隔，如：4,5,6', width: 350, prop: "nextPriceTitle2" },
        { type: "input", label: "二级起价格", width: 350, prop: "nextPrice2" },
        { type: "input", label: "三级起月份", placeholder:'英文逗号分隔，如：7,8,9', width: 350, prop: "nextPriceTitle3" },
        { type: "input", label: "三级起价格", width: 350, prop: "nextPrice3" },
        { type: "input", label: "会员规则", width: 350, prop: "cardRule" },
        { type: "radio", label: "状态", width: 350, prop: "status", radios: [
			{value: 1, label: '上架'},
			{value: 2, label: '下架'}
		] }
      ],
      formRules: {
        renewalPlanId: [{ validator: (rule, value, callback) => {
          const id = value == null ? '' : String(value).trim();
          if (!id && Number(this.formData.autoPay) > 0) return callback(new Error('开启自动续费时请填写模板 ID'));
          if (id && !/^[1-9][0-9]{0,19}$/.test(id)) return callback(new Error('模板 ID 须为最多20位的正整数'));
          callback();
        }, trigger: 'blur' }],
        cardType: [
          { required: true, message: '请输入', trigger: 'blur' },
        ],
        cardPrice: [
          { required: false, message: '请输入', trigger: 'blur' },
        ],
        validity: [
          { required: true, message: '请输入', trigger: 'blur' },
        ],
        useCount: [
          { required: true, message: '请输入', trigger: 'blur' },
        ],
      },
      formHandle: [
        {
          label: "确认",
          type: "primary",
          icon: "el-icon-circle-plus-outline",
          handle: e => this.elFormSubmit(),
        },
        {
          label: "取消",
          icon: "el-icon-circle-close",
          handle: e => this.elFormVisible(),
        },
      ],
    };
  },
  created() { },
  mounted() {
    this.getData();
	this.getStoreList()
  },
  methods: {
    selectCouponType(value) {
      if (value !== 'coupon') return;
      if (this.formData.fitCardId) {
        this.formData.cardNature = this.editingCardNature;
        this.formData.cardType = this.editingCardType;
        this.$message.warning('已有会员卡不能转换为优惠券，请新增');
        return;
      }
      this.$refs.elForm.dialogFormVisible = false;
      this.cardSection = 'coupons';
      this.$refs.couponPacks.open();
    },
    openMembershipForm(selection) {
      this.cardSection = 'cards';
      this.elFormVisible('新增');
      this.formData.cardType = selection.type;
      this.formData.cardNature = selection.nature;
    },
    del(row) {
      this.$confirm('确定要删除吗?', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(async () => {
        var res = await this.apis.fitcard_delete(
          [row.fitCardId]
        );
        this.$message({
          type: 'success',
          message: '删除成功!'
        });
        this.getData();
      }).catch(() => {

      });
    },
	async getStoreList() {
		var res = await this.apis.store_list({
			page: 1,
        	limit: 999,
		});
		  let list = res.page.list
		  list.forEach(item=>{
				item.value = item.storeAddrId
				item.label = item.storeName
			})


      this.formCols[this.labIndex(this.formCols, '可用门店')].options = list;
      this.formCols[this.labIndex(this.formCols, '可见门店')].options = list;
	},
    async getData() {
      var res = await this.apis.fitcard_list({
        page: this.pagination.offset,
        limit: this.pagination.limit,
		status: this.searchData.status
      });
      var list = res.pages.list || [];
	  list.map(res => {
	  	res.storeAddrIds = res.storeAddrIds ? res.storeAddrIds.split(',') : []
		res.storeAddrIds = res.storeAddrIds.map(rres => {
			return rres * 1
		})
		res.showStoreAddrIds = res.showStoreAddrIds ? res.showStoreAddrIds.split(',') : []
		res.showStoreAddrIds = res.showStoreAddrIds.map(rres => {
			return rres * 1
		})
	  })
	  console.log(list)
      this.tableData = list;
      this.pagination.total = res.pages.totalCount;
    },
    page() {
      this.getData();
    },
    createdAcc() {
      this.elFormVisible();
    },
    async elFormDetail(row) {
      // 打开弹窗会重置表单，先打开再填值，避免再次编辑时丢失卡片资料。
      this.elFormVisible(row.fitCardId ? '编辑' : '新增')
      Object.keys(this.formData).forEach((key) => {
		this.formData[key] = row[key];
	  });
      this.formData.cardNature = row.cardNature == null ? 0 : Number(row.cardNature)
      this.editingCardNature = this.formData.cardNature
      this.editingCardType = this.formData.cardType
    },
    elFormSubmit() {
      this.$refs.elForm.$refs.ruleForm.validate((valid) => {
        if (valid) {
          this.submit();
        }
      })
    },
    async submit() {
	  let formData = Object.assign({}, this.formData)
      formData.renewalPlanId = String(formData.renewalPlanId || '').trim();
	  formData.nextPriceTitle = formData.nextPriceTitle.replace(/，/ig, ',')
	  formData.nextPriceTitle2 = formData.nextPriceTitle2.replace(/，/ig, ',')
	  formData.nextPriceTitle3 = formData.nextPriceTitle3.replace(/，/ig, ',')
	  formData.storeAddrIds = formData.storeAddrIds.join(',')
	  formData.showStoreAddrIds = formData.showStoreAddrIds.join(',')
      formData.studentPrice = formData.studentPrice === '' || formData.studentPrice == null ? null : Number(formData.studentPrice);
      if (formData.studentPrice !== null && (!Number.isFinite(formData.studentPrice) || formData.studentPrice <= 0 || !/^\d+(\.\d{1,2})?$/.test(String(formData.studentPrice)))) {
        this.$message.error('学生价须大于0且最多两位小数');
        return;
      }
      if (!formData.fitCardId) {
        var res = await this.apis.fitcard_save(formData);
      } else {
        var res = await this.apis.fitcard_update(formData);
      }
      this.elFormVisible();

      this.getData();

    },
	async changeStatus(row) {
		row.storeAddrIds = row.storeAddrIds.join(',')
		row.showStoreAddrIds = row.showStoreAddrIds.join(',')
		var res = await this.apis.fitcard_update(row);
		//this.getData();
	}
  },
};
</script>

<style scoped lang="scss">
</style>
