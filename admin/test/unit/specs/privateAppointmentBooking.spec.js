import Vue from 'vue'
import Appointment from '@/views/modules/sys/appointment.vue'

jest.mock('vue-qr', () => ({}))

describe('后台代约上课门店', () => {
  let vm
  beforeEach(() => {
    vm = new Vue(Appointment)
    vm.apis = {
      privateAppointment_bookingStores: jest.fn(),
      privateAppointment_coachBook: jest.fn(() => Promise.resolve({ code: 0 })),
      privateAppointment_productOptions: jest.fn(() => Promise.resolve({ list: [] }))
    }
    vm.$message = { warning: jest.fn(), error: jest.fn(), success: jest.fn() }
    vm.getData = jest.fn()
    vm.bookForm = { coachId: 2, memberId: 100, productId: 1, storeId: '',
      appointmentDate: '2099-01-01', startTime: '10:00', endTime: '11:00' }
  })
  afterEach(() => vm.$destroy())

  it('单一可约门店自动选中，提交携带实际上课门店', async () => {
    vm.apis.privateAppointment_bookingStores.mockImplementation(() => Promise.resolve({ list: [{ storeId: 20, storeName: '门店二' }] }))
    await vm.loadBookingStores()
    expect(vm.bookForm.storeId).toBe(20)
    vm.submitBook()
    expect(vm.apis.privateAppointment_coachBook.mock.calls[0][0].storeId).toBe(20)
  })

  it('多个门店要求明确选择，未选择不能提交', async () => {
    vm.apis.privateAppointment_bookingStores.mockImplementation(() => Promise.resolve({ list: [{ storeId: 10 }, { storeId: 20 }] }))
    await vm.loadBookingStores()
    vm.submitBook()
    expect(vm.bookForm.storeId).toBe('')
    expect(vm.apis.privateAppointment_coachBook).not.toHaveBeenCalled()
  })

  it('切换教练后忽略迟到的旧门店响应', async () => {
    let resolveOld
    vm.apis.privateAppointment_bookingStores.mockImplementation(() => new Promise(resolve => { resolveOld = resolve }))
    const request = vm.loadBookingStores()
    vm.bookForm.coachId = 3
    vm.onCoachChange()
    resolveOld({ list: [{ storeId: 20 }] })
    await request
    expect(vm.bookForm.storeId).toBe('')
    expect(vm.bookingStoreOptions).toEqual([])
  })

  it('门店加载失败时清空旧门店并提示重试', async () => {
    vm.bookForm.storeId = 10
    vm.apis.privateAppointment_bookingStores.mockImplementation(() => Promise.reject(new Error('failed')))
    await vm.loadBookingStores()
    expect(vm.bookForm.storeId).toBe('')
    expect(vm.bookingStoreLoading).toBe(false)
    expect(vm.$message.error).toHaveBeenCalled()
  })
})
